package com.gzc.just.play.last.war.sceneserver.config;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

import com.gzc.just.play.last.war.common.config.cs.ConfigPayloadCodec;
import com.gzc.just.play.last.war.common.config.cs.ConfigPayloadFormatException;
import com.gzc.just.play.last.war.common.config.cs.GoodsEffect;
import com.gzc.just.play.last.war.common.config.cs.SFightProperty;
import com.gzc.just.play.last.war.common.config.cs.SGoodsCfg;
import com.gzc.just.play.last.war.common.config.cs.SHeroCfg;
import com.gzc.just.play.last.war.common.config.cs.SNPCCfg;
import com.gzc.just.play.last.war.common.config.cs.UpInfo;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitUtils;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * 单位配置管理器（迁移中间态）：承载单位体型/碰撞/视野等“非技能类”配置。
 * <p>
 * 目标：逐步替换 {@link GameUnit} / {@link com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession}
 * 中对碰撞半径与碰撞组的硬编码近似，使其可以按 C++ 配置表对齐。
 * <p>
 * 说明：当前仅提供内存注册（供测试/增量接入使用）；后续可接入配置下行或文件加载。
 */
public class UnitConfigManager {

    private static final Logger LOGGER = LoggerFactory.getLogger(UnitConfigManager.class);

    /** 配置 payload 编解码器（CS 与 SS 共用，见 ConfigPayloadCodec） */
    @Autowired
    private ConfigPayloadCodec codec;

    /**
     * 对齐 C++ `ENPCCate`：`eNPCCate_Building = 3`（`FBAll_Const.h:1128-1132`）。
     *
     * 建筑判定不能只看这一层：商店（21002）的 npcCate 也是 3，必须再判 npcCateChild。
     */
    public static final int NPC_CATE_BUILDING = 3;

    /**
     * 对齐 C++ `ENPCCateChild`：`eNPCChild_BUILD_Altar = 10`（`FBAll_Const.h:1101-1113`）。
     */
    public static final int NPC_CATE_CHILD_ALTAR = 10;

    /**
     * `baseFp` 是 C++ `SFightProperty` 的内存镜像，下标按 struct 声明顺序（不是 EEffectCate 枚举下标）。
     * 顺序见 `CsCfgCodecs#putFightProperty`：phyAtt/magicAtt/phyDef/magicDef/moveSpeed/attackSpeed/
     * attackDist/maxHP/maxMP/hpRecover/...
     */
    private static final int FP_INDEX_MOVE_SPEED = 4;

    private static final int FP_INDEX_MAX_HP = 7;

    private static final int FP_INDEX_MAX_MP = 8;

    /** 对齐 C++ SFightProperty::n32AttackDist 在 struct 里的下标（toFightPropertyArray 下标 6）。 */
    private static final int FP_INDEX_ATTACK_DIST = 6;

    /** 对齐 C++ SFightProperty::n32ReliveSecond 在 struct 里的下标（UnitConfigManager.toFightPropertyArray 下标 11）。 */
    private static final int FP_INDEX_RELIVE_SECOND = 11;

    /**
     * 对齐 C++ `ENPCCateChild`：`eNPCChild_BUILD_Base = 11`（`FBAll_Const.h:1101-1113`）。
     *
     * C++ 的基地判定只看子类型（`SSBattle_Func.cpp:316`），从不硬编码 npcTypeId——
     * 硬编码会漏掉另一批地图的基地（如 21020/21021）。
     */
    public static final int NPC_CATE_CHILD_BASE = 11;

    /**
     * 对齐 C++ `ChangeFPInAbsorb`：吸附时的属性加成条目。
     * <p>
     * 每条对应 C++ `SNPCCfg.n32AbsorbAttriChange[i]`（固定值）+ `n32ConsumePer[i]`（百分比千分比）。
     */
    public static final class AbsorbFpEntry {
        public int effectCate;   // EEffectCate 索引

        public int changeNum;    // 固定值加减（n32AbsorbAttriChange）

        public int percent;      // 百分比千分比（n32ConsumePer）
    }

    public static final class UnitConfig {
        public double collisionRadius;

        public GameUnit.ImpactType impactType;

        public GameUnit.ImpactGroup impactGroup;

        public long visibilityRange;

        // NPC 分类（对齐 C++ SNPCCfg）
        public int npcCate;

        public int npcCateChild;

        public int absorbConsumeCp;

        public int absorbSkillId;

        /** 对齐 C++ ChangeFPInAbsorb：吸附时的属性加成列表（n32AbsorbAttriChange + n32ConsumePer）。 */
        public List<AbsorbFpEntry> absorbFpEntries = new ArrayList<>();

        /** 对齐 C++ `GetEmitPos`：单位表现层发射偏移（`cEmitPos`）。 */
        public Vector3 emitPosOffset = new Vector3(0, 0, 0);

        /** 对齐 C++ `GetOnHitPos`：单位表现层命中偏移（`cOnHitPos`）。 */
        public Vector3 onHitPosOffset = new Vector3(0, 0, 0);

        // ==================== HeroCfg 扩展（机器人 AI：PrepareSkill/BuyItem） ====================

        // 对齐 C++ `SHeroCfg`：仅解析“机器人需要的子集”。
        // - heroSkillList：aun32SkillList[c_n32MaxHeroSkillNum]（C++ 为 7）
        // - buyItemList：aun32BuyItemList[32]
        public int[] heroSkillList;

        public int[] buyItemList;

        // 3.3：SHeroCfg / SNPCCfg 完整字段
        public int magicCate;

        public int attackWay;

        public int baseExp;

        public int expGrowth;

        public int[] baseFp = new int[20];

        public int[] growthFp = new int[20];

        public int cpRecover;

        public int[] heroPassiveSkillList;

        public int race;

        public int aiCate;

        public int aiTarId;

        public int pursueDist;

        public int guardDist;

        public int attMode;

        public int gotExp;

        public int killGotCp;

        public boolean canControl;

        public int campId;

        public int shopId;

        public int wmGroupCate;

        public boolean locked;

        public int[] npcSkillList;

        public int[] npcPassiveSkillIds;

        /**
         * 对齐 C++ `SFightProperty::n32MoveSpeed`（`baseFp` 下标 4）。
         * <p>
         * C++ 侧由 `CSSGUParameterMgr::AddBaseGroup` 把它写进 `eEffectCate_MoveSpeed`
         * （`SSGUParameterMgr.cpp:46`），单位实际移动速度取自配置，而不是构造时的硬编码值。
         */
        public int getBaseMoveSpeed() {
            return fightPropertyAt(FP_INDEX_MOVE_SPEED);
        }

        /** 对齐 C++ `SFightProperty::n32MaxHP`（`baseFp` 下标 7，`SSGUParameterMgr.cpp:51`）。 */
        public int getBaseMaxHp() {
            return fightPropertyAt(FP_INDEX_MAX_HP);
        }

        /** 对齐 C++ `SFightProperty::n32MaxMP`（`baseFp` 下标 8，`SSGUParameterMgr.cpp:52`）。 */
        public int getBaseMaxMp() {
            return fightPropertyAt(FP_INDEX_MAX_MP);
        }

        /**
         * 对齐 C++ SFightProperty::n32AttackDist（baseFp 下标 6，SSGUParameterMgr.cpp:64
         * 把它写进 eEffectCAte_AttackDist）。普攻与索敌的距离判定以它为准。
         */
        public int getBaseAttackDist() {
            return fightPropertyAt(FP_INDEX_ATTACK_DIST);
        }

        /**
         * 对齐 C++ SFightProperty::n32ReliveSecond（baseFp 下标 11，SSGUParameterMgr.cpp:55
         * 把它写进 eEffectCate_ReliveTime）。该值在 C++ 里按毫秒参与比较，见 CSSHero::CheckDeadState。
         */
        public int getBaseReliveSecond() {
            return fightPropertyAt(FP_INDEX_RELIVE_SECOND);
        }

        private int fightPropertyAt(int index) {
            return (baseFp != null && index >= 0 && index < baseFp.length) ? baseFp[index] : 0;
        }

        public UnitConfig() {
        }

        public UnitConfig(double collisionRadius, GameUnit.ImpactType impactType, GameUnit.ImpactGroup impactGroup,
            long visibilityRange) {
            this.collisionRadius = collisionRadius;
            this.impactType = impactType;
            this.impactGroup = impactGroup;
            this.visibilityRange = visibilityRange;
        }
    }

    public enum GoodsCostType {
        INVALID(0), PERSONAL(1), TEAM(2);

        private final int code;

        GoodsCostType(int code) {
            this.code = code;
        }

        public int getCode() {
            return code;
        }

        public static GoodsCostType fromCode(int code) {
            return switch (code) {
                case 1 -> PERSONAL;
                case 2 -> TEAM;
                default -> INVALID;
            };
        }
    }

    public static final class GoodsComposeUpConfig {
        public int parentTypeId;

        public int brotherTypeId;
    }

    public static final class GoodsEffectConfig {
        public int attrType;

        public int value;

        public int percent;
    }

    public static final class GoodsBuyConfig {
        public int goodsTypeId;

        public int skillId;

        public int useTimes;

        public int cpCostType;

        public int cpCost;

        public boolean canBuyWhenDead;

        public boolean usedDestroy;

        public boolean usedAfterBuyed;

        public boolean uniqueId;

        public int overlapTimes;

        public int uniqueTypeId;

        public int combineCpCost;

        public int downChild1Type;

        public int downChild2Type;

        public List<GoodsEffectConfig> effects = new ArrayList<>();

        public List<Integer> passiveSkillIds = new ArrayList<>();

        public List<GoodsComposeUpConfig> upComposeList = new ArrayList<>();
    }

    public static final class GoodsBuyPlan {
        public GoodsBuyConfig originalGoods;

        public GoodsBuyConfig finalGoods;

        public int consumeCp;

        public int cpCostType;

        public boolean composed;

        public List<Integer> consumeSlots = new ArrayList<>();
    }

    private final Map<Integer, UnitConfig> heroCfgByTypeId = new ConcurrentHashMap<>();

    private final Map<Integer, UnitConfig> npcCfgByTypeId = new ConcurrentHashMap<>();

    private final Map<Integer, GoodsBuyConfig> goodsCfgByTypeId = new ConcurrentHashMap<>();

    private final Map<GameObjectType, UnitConfig> defaultCfgByObjType = new ConcurrentHashMap<>();

    public UnitConfigManager() {
    }

    public void registerHeroConfig(int heroTypeId, UnitConfig cfg) {
        if (heroTypeId > 0 && cfg != null) {
            heroCfgByTypeId.put(heroTypeId, cfg);
        }
    }

    public void registerNpcConfig(int npcTypeId, UnitConfig cfg) {
        if (npcTypeId > 0 && cfg != null) {
            npcCfgByTypeId.put(npcTypeId, cfg);
        }
    }

    public void registerDefaultByObjType(GameObjectType type, UnitConfig cfg) {
        if (type != null && cfg != null) {
            defaultCfgByObjType.put(type, cfg);
        }
    }

    public UnitConfig getConfig(GameUnit unit) {
        if (unit == null) {
            return null;
        }

        if (unit instanceof Hero h) {
            UnitConfig cfg = heroCfgByTypeId.get(h.getHeroTypeId());
            if (cfg != null) {
                return cfg;
            }
        }

        if (unit instanceof NPC n) {
            UnitConfig cfg = npcCfgByTypeId.get(n.getNpcTypeId());
            if (cfg != null) {
                return cfg;
            }
        }

        GameObjectType t = unit.getObjectType();
        if (t == null) {
            return null;
        }
        return defaultCfgByObjType.get(t);

    }

    /**
     * 取指定英雄类型 ID 的单位配置。
     *
     * @param heroTypeId 英雄类型 ID
     * @return 配置；未注册返回 null
     */
    public UnitConfig getHeroConfigByTypeId(int heroTypeId) {
        if (heroTypeId <= 0) {
            return null;
        }
        return heroCfgByTypeId.get(heroTypeId);
    }

    public UnitConfig getNpcConfigByTypeId(int npcTypeId) {
        if (npcTypeId <= 0) {
            return null;
        }
        return npcCfgByTypeId.get(npcTypeId);
    }

    public int getNpcAbsorbSkillId(int npcTypeId) {
        UnitConfig cfg = getNpcConfigByTypeId(npcTypeId);
        return cfg != null ? Math.max(0, cfg.absorbSkillId) : 0;
    }

    public int getNpcAbsorbCost(NPC npc) {
        if (npc == null) {
            return -1;
        }
        UnitConfig cfg = getNpcConfigByTypeId(npc.getNpcTypeId());
        if (cfg == null) {
            return -1;
        }
        int consumeCp = Math.max(0, cfg.absorbConsumeCp);
        if (consumeCp > 0 && npc.getBelongAltar() > 0) {
            return consumeCp * 2;
        }
        return consumeCp;
    }

    public void registerGoodsBuyConfig(int goodsTypeId, GoodsBuyConfig cfg) {
        if (goodsTypeId > 0 && cfg != null) {
            cfg.goodsTypeId = goodsTypeId;
            goodsCfgByTypeId.put(goodsTypeId, cfg);
        }
    }

    public GoodsBuyConfig getGoodsBuyConfig(int goodsTypeId) {
        if (goodsTypeId <= 0) {
            return null;
        }
        return goodsCfgByTypeId.get(goodsTypeId);
    }

    public int getGoodsBuyCost(int goodsTypeId) {
        GoodsBuyConfig cfg = getGoodsBuyConfig(goodsTypeId);
        return cfg != null ? Math.max(0, cfg.cpCost) : -1;
    }

    public int getGoodsBuyCost(Hero hero, int goodsTypeId) {
        GoodsBuyPlan plan = buildGoodsBuyPlan(hero, goodsTypeId);
        return plan != null ? Math.max(0, plan.consumeCp) : -1;
    }

    public GoodsCostType getGoodsBuyCostType(int goodsTypeId) {
        GoodsBuyConfig cfg = getGoodsBuyConfig(goodsTypeId);
        return cfg != null ? GoodsCostType.fromCode(cfg.cpCostType) : GoodsCostType.INVALID;
    }

    public boolean canBuyGoodsWhenDead(int goodsTypeId) {
        GoodsBuyConfig cfg = getGoodsBuyConfig(goodsTypeId);
        return cfg != null && cfg.canBuyWhenDead;
    }

    public GoodsBuyPlan buildGoodsBuyPlan(Hero hero, int goodsTypeId) {
        GoodsBuyConfig originalCfg = getGoodsBuyConfig(goodsTypeId);
        if (originalCfg == null) {
            return null;
        }

        GoodsBuyPlan plan = new GoodsBuyPlan();
        plan.originalGoods = originalCfg;
        plan.finalGoods = originalCfg;
        plan.consumeCp = Math.max(0, originalCfg.cpCost);
        plan.cpCostType = originalCfg.cpCostType;
        if (hero == null) {
            return plan;
        }

        LinkedHashSet<Integer> consumeSlots = new LinkedHashSet<>();
        boolean downComposed = collectDownComposeSlots(hero, originalCfg, consumeSlots, new HashSet<>());
        if (downComposed) {
            plan.consumeCp = Math.max(0, originalCfg.cpCost - calculateConsumedGoodsCost(hero, consumeSlots));
        }

        GoodsBuyConfig upComposedCfg = tryUpCompose(hero, originalCfg, consumeSlots, new HashSet<>());
        if (upComposedCfg != null) {
            plan.finalGoods = upComposedCfg;
        }

        plan.cpCostType = plan.finalGoods.cpCostType;
        plan.composed = downComposed || plan.finalGoods.goodsTypeId != originalCfg.goodsTypeId;
        plan.consumeSlots = new ArrayList<>(consumeSlots);
        return plan;

    }

    /**
     * 获取英雄购买序列（对齐 C++ SHeroCfg::aun32BuyItemList[32]）。
     */
    public int[] getHeroBuyItemList(int heroTypeId) {
        UnitConfig cfg = heroCfgByTypeId.get(heroTypeId);
        return (cfg != null) ? cfg.buyItemList : null;
    }

    /**
     * 获取英雄技能槽列表（对齐 C++ SHeroCfg::aun32SkillList[7]）。
     */
    public int[] getHeroSkillList(int heroTypeId) {
        UnitConfig cfg = heroCfgByTypeId.get(heroTypeId);
        return (cfg != null) ? cfg.heroSkillList : null;
    }

    /**
     * 将配置应用到 unit 的运行时字段（推荐在创建/注册 unit 时调用一次）。
     */
    public void applyTo(GameUnit unit) {
        UnitConfig cfg = getConfig(unit);
        if (cfg == null || unit == null) {
            return;
        }

        if (cfg.collisionRadius > 0) {
            GameUnitUtils.setCollisionRadius(unit, cfg.collisionRadius);
        }
        if (cfg.impactType != null) {
            GameUnitUtils.setImpactType(unit, cfg.impactType);
        }
        if (cfg.impactGroup != null) {
            GameUnitUtils.setImpactGroupId(unit, cfg.impactGroup);
        }
        if (cfg.visibilityRange > 0) {
            unit.setVisibilityRange(cfg.visibilityRange);
        }
        if (unit instanceof NPC npc) {
            GameObjectType resolvedType = resolveNpcObjectType(npc, cfg);
            if (resolvedType != null) {
                npc.setObjectType(resolvedType);
            }
            // 对齐 C++ CSSNPC::LoadNPCCfg -> CSSGUParameterMgr::AddBaseGroup：
            // NPC 的 MaxHP/MaxMP/MoveSpeed 全部来自 NPCCfg 的 SFightProperty，出生时 CurHP 初始化为 MaxHP。
            // Java 侧各 spawn 点过去硬编码 1000/0/4，会同时造成「血条数值不对」与「小兵几乎不前进」。
            int cfgMaxHp = cfg.getBaseMaxHp();
            if (cfgMaxHp > 0) {
                npc.setMaxHealth(cfgMaxHp);
                npc.setCurrentHealth(cfgMaxHp);
            }
            int cfgMaxMp = cfg.getBaseMaxMp();
            if (cfgMaxMp > 0) {
                npc.setMaxMana(cfgMaxMp);
                npc.setCurrentMana(cfgMaxMp);
            }
            int cfgAttackDist = cfg.getBaseAttackDist();
            if (cfgAttackDist > 0) {
                GameUnitUtils.setAttackDist(npc, cfgAttackDist);
            }
            int cfgMoveSpeed = cfg.getBaseMoveSpeed();
            if (cfgMoveSpeed > 0) {
                // moveSpeed 是「当前生效速度」，speed 是「基础速度」；两者都要覆盖，
                // 否则 moveToPositionWithPath 里的 Math.min(speed, this.speed) 仍会被旧值压住。
                GameUnitUtils.setSpeed(npc, cfgMoveSpeed);
                GameUnitUtils.setMoveSpeed(npc, cfgMoveSpeed);
            }
        }
    }

    private static GameObjectType resolveNpcObjectType(NPC npc, UnitConfig cfg) {
        if (npc == null || cfg == null) {
            return npc != null ? npc.getObjectType() : null;
        }
        if (cfg.npcCate == 3) {
            return GameObjectType.BUILDING;
        }
        if (cfg.npcCate == 2) {
            return GameObjectType.SOLDIER;
        }
        if (cfg.npcCate == 1) {
            return GameObjectType.MONSTER;
        }
        return npc.getObjectType();
    }

    // ==================== CS->SS 表下发：HeroCfg/NPCCfg（proto string 里装 struct bytes） ====================

    /** 机器人可选英雄池的 eOT 区间（C++ AddHeroCfg：eOT >= 10000 && eOT < 15000） */
    private static final int ROBOT_HERO_EOT_MIN = 10000;

    private static final int ROBOT_HERO_EOT_MAX = 15000;

    /** GetRobotUseHeroVec 的等价物：AI 选英雄时从这个池里取 */
    private final java.util.List<Integer> robotChooseHeroList = new java.util.ArrayList<>();

    public java.util.List<Integer> getRobotChooseHeroList() {
        return java.util.List.copyOf(robotChooseHeroList);
    }

    /**
     * 对齐 C++：CS 下发 `NotifyHeroCfgList`，cfg[i] 为二进制 struct `SHeroCfg` 的内存镜像。
     * <p>
     * 当前只落地“碰撞参数”：heroTypeId + collideRadius。
     */
    public void loadHeroCfgList(CSToSS.NotifyHeroCfgList msg) {
        if (msg == null) {
            return;
        }

        // C++ 下发通常是全量表：这里按“全量覆盖”更新。
        heroCfgByTypeId.clear();
        robotChooseHeroList.clear();

        int ok = 0;
        int bad = 0;
        for (int i = 0; i < msg.getCfgCount(); i++) {
            SHeroCfg src;
            try {
                src = codec.decode(msg.getCfgBytes(i).toByteArray(), SHeroCfg.class);
            } catch (ConfigPayloadFormatException e) {
                LOGGER.error("[UnitConfig] failed to decode HeroCfg index={} reason={}", i, e.getMessage());
                bad++;
                continue;
            }
            if (src == null || src.eOT <= 0) {
                bad++;
                continue;
            }

            UnitConfig cfg = toUnitConfig(src);
            registerHeroConfig(src.eOT, cfg);

            // 移植 C++ AddHeroCfg（SSCfgMgr.cpp:302）：该区间的英雄额外进入机器人可选英雄池
            if (src.eOT >= ROBOT_HERO_EOT_MIN && src.eOT < ROBOT_HERO_EOT_MAX) {
                robotChooseHeroList.add(src.eOT);
            }
            ok++;
        }
        LOGGER.info("Load HeroCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    /**
     * 对齐 C++：CS 下发 `NotifyNPCCfgList`，cfg[i] 为二进制 struct `SNPCCfg` 的内存镜像。
     * <p>
     * 当前只落地“碰撞参数”：npcTypeId + collideRadius + eNPCCate 映射（ImpactType/ImpactGroup）。
     */
    public void loadNpcCfgList(CSToSS.NotifyNPCCfgList msg) {
        if (msg == null) {
            return;
        }

        npcCfgByTypeId.clear();

        int ok = 0;
        int bad = 0;
        for (int i = 0; i < msg.getCfgCount(); i++) {
            SNPCCfg src;
            try {
                src = codec.decode(msg.getCfgBytes(i).toByteArray(), SNPCCfg.class);
            } catch (ConfigPayloadFormatException e) {
                LOGGER.error("[UnitConfig] failed to decode NPCCfg index={} reason={}", i, e.getMessage());
                bad++;
                continue;
            }
            ParsedNpcCfg parsed = toNpcConfig(src);
            if (parsed == null || parsed.npcTypeId <= 0) {
                bad++;
                continue;
            }

            registerNpcConfig(parsed.npcTypeId, parsed.unitCfg);
            ok++;
        }
        LOGGER.info("Load NPCCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    /**
     * 对齐 C++：CS 下发 `NotifyGoodsCfgList`，cfg[i] 为二进制 struct `SGoodsCfg` 的内存镜像。
     * <p>
     * 当前承载 BuyItem/AskBuyGoods 与物品运行态所需字段：
     * goodsTypeId / skillId / sGoodsEffect[] / n32UseTimes / n32CPCostType / n32CPCost /
     * bIfCanBuyWhenDeath / bUniqueID / un32UniqueTypeID / n32OverlapTimes /
     * bUsedAfterBuyed / bDestroyAfterUsed / lun32PassiveSkillID[] / n32CombineCPCost / sGoodsCompose。

     */
    public void loadGoodsCfgList(CSToSS.NotifyGoodsCfgList msg) {
        if (msg == null) {
            return;
        }

        goodsCfgByTypeId.clear();

        int ok = 0;
        int bad = 0;
        for (int i = 0; i < msg.getCfgCount(); i++) {
            SGoodsCfg src;
            try {
                src = codec.decode(msg.getCfgBytes(i).toByteArray(), SGoodsCfg.class);
            } catch (ConfigPayloadFormatException e) {
                LOGGER.error("[UnitConfig] failed to decode GoodsCfg index={} reason={}", i, e.getMessage());
                bad++;
                continue;
            }
            ParsedGoodsCfg parsed = toGoodsConfig(src);
            if (parsed == null || parsed.goodsTypeId <= 0) {
                bad++;
                continue;
            }

            registerGoodsBuyConfig(parsed.goodsTypeId, parsed.goodsCfg);
            ok++;
        }
        LOGGER.info("Load GoodsCfg: ok={} bad={} total={}", ok, bad, msg.getCfgCount());
    }

    /** SHeroCfg → UnitConfig（字段名即契约，不再依赖 struct 字节 offset） */
    private static UnitConfig toUnitConfig(SHeroCfg src) {
        UnitConfig cfg = new UnitConfig();
        cfg.collisionRadius = toWorldRadius(src.collideRadius);
        cfg.magicCate = src.magicCate;
        cfg.attackWay = src.attackWay;
        cfg.baseExp = src.baseExp;
        cfg.expGrowth = src.expGrowth;
        cfg.baseFp = toFightPropertyArray(src.baseFP);
        cfg.growthFp = toFightPropertyArray(src.growthFP);
        cfg.cpRecover = src.cpRecover;
        cfg.heroPassiveSkillList = src.passitiveSkillList.clone();
        cfg.heroSkillList = src.skillList.clone();
        cfg.emitPosOffset = toVector3(src.emitPos);
        cfg.onHitPosOffset = toVector3(src.onHitPos);
        cfg.buyItemList = src.buyItemList.clone();

        // 对齐 C++：英雄默认 GROUP + HERO 组
        cfg.impactType = GameUnit.ImpactType.GROUP;
        cfg.impactGroup = GameUnit.ImpactGroup.HERO;
        return cfg;
    }

    private static final class ParsedGoodsCfg {
        final int goodsTypeId;

        final GoodsBuyConfig goodsCfg;

        private ParsedGoodsCfg(int goodsTypeId, GoodsBuyConfig goodsCfg) {
            this.goodsTypeId = goodsTypeId;
            this.goodsCfg = goodsCfg;
        }
    }

    /** SGoodsCfg → GoodsBuyConfig（字段名即契约，不再依赖 struct 字节 offset） */
    private static ParsedGoodsCfg toGoodsConfig(SGoodsCfg src) {
        if (src == null || src.eOT <= 0) {
            return null;
        }

        GoodsBuyConfig cfg = new GoodsBuyConfig();
        cfg.goodsTypeId = src.eOT;
        for (GoodsEffect effect : src.effectList) {
            if (effect == null) {
                continue;
            }
            GoodsEffectConfig effectCfg = new GoodsEffectConfig();
            effectCfg.attrType = effect.attr;
            effectCfg.value = effect.val;
            effectCfg.percent = effect.percent;
            if (effectCfg.attrType <= 0 || (effectCfg.value == 0 && effectCfg.percent == 0)) {
                continue;
            }
            cfg.effects.add(effectCfg);
        }
        cfg.useTimes = src.useTimes;
        cfg.usedDestroy = src.usedDestory;
        cfg.skillId = Math.max(0, src.skillID);
        for (int passiveSkillId : src.passiveSkillID) {
            if (passiveSkillId > 0) {
                cfg.passiveSkillIds.add(passiveSkillId);
            }
        }
        cfg.usedAfterBuyed = src.usedAfterBuyed;
        cfg.uniqueId = src.uniqueID;
        cfg.overlapTimes = Math.max(1, src.overlapTimes);
        cfg.cpCostType = src.cpCostType;
        cfg.cpCost = Math.max(0, src.cpCost);
        cfg.uniqueTypeId = Math.max(0, src.uniqueTypeID);
        cfg.combineCpCost = Math.max(0, src.combineCPCost);
        cfg.downChild1Type = Math.max(0, src.compose.child1Type);
        cfg.downChild2Type = Math.max(0, src.compose.child2Type);
        cfg.canBuyWhenDead = src.ifCanBuyWhenDeath;

        for (UpInfo up : src.compose.upInfo) {
            if (up == null || up.parentType <= 0 || up.brotherType <= 0) {
                continue;
            }
            GoodsComposeUpConfig upCfg = new GoodsComposeUpConfig();
            upCfg.parentTypeId = up.parentType;
            upCfg.brotherTypeId = up.brotherType;
            cfg.upComposeList.add(upCfg);
        }

        return new ParsedGoodsCfg(src.eOT, cfg);
    }

    private static final class ParsedNpcCfg {
        final int npcTypeId;

        final UnitConfig unitCfg;

        private ParsedNpcCfg(int npcTypeId, UnitConfig unitCfg) {
            this.npcTypeId = npcTypeId;
            this.unitCfg = unitCfg;
        }
    }

    /** SNPCCfg → UnitConfig（字段名即契约，不再依赖 struct 字节 offset） */
    private static ParsedNpcCfg toNpcConfig(SNPCCfg src) {
        if (src == null || src.eOT <= 0) {
            return null;
        }

        UnitConfig cfg = new UnitConfig();
        cfg.collisionRadius = toWorldRadius(src.collideRadius);
        cfg.npcCate = src.npcCate;
        cfg.npcCateChild = src.npcCateChild;
        cfg.race = src.race;
        cfg.magicCate = src.magicCate;
        cfg.aiCate = src.aiCate;
        cfg.aiTarId = src.aiTarID;
        cfg.pursueDist = src.pursueDist;
        cfg.guardDist = src.guardDist;
        cfg.attMode = src.attMode;
        cfg.attackWay = src.attackWay;
        cfg.baseFp = toFightPropertyArray(src.baseFP);
        cfg.gotExp = src.gotExp;
        cfg.killGotCp = src.killGotCP;
        cfg.canControl = src.ifCanControl;
        cfg.npcSkillList = src.skillList.clone();
        cfg.npcPassiveSkillIds = src.passiveSkillID.clone();
        cfg.campId = src.campID;
        cfg.shopId = src.shopID;
        cfg.wmGroupCate = src.wmGroupCate;
        cfg.locked = src.isLocked;
        cfg.emitPosOffset = toVector3(src.emitPos);
        cfg.onHitPosOffset = toVector3(src.onHitPos);

        // 吸附相关：对齐 C++ ChangeFPInAbsorb（n32ConsumeCP 与 aun32SkillList[1]）
        cfg.absorbConsumeCp = Math.max(0, src.consumeCP);
        cfg.absorbSkillId = src.skillList.length > 1 ? Math.max(0, src.skillList[1]) : 0;

        // 对齐 C++ ChangeFPInAbsorb：n32AbsorbAttriChange[i]（固定值）+ n32ConsumePer[i]（千分比）
        for (int i = 0; i < src.absorbAttriChange.length; i++) {
            int changeNum = src.absorbAttriChange[i];
            int percent = i < src.consumePer.length ? src.consumePer[i] : 0;
            if (changeNum != 0 || percent != 0) {
                AbsorbFpEntry entry = new AbsorbFpEntry();
                entry.effectCate = i;
                entry.changeNum = changeNum;
                entry.percent = percent;
                cfg.absorbFpEntries.add(entry);
            }
        }

        // ENPCCate: 1=WideAnimal, 2=Solider, 3=Building

        // 对齐 C++ SSNPC::GetImpactType/GetDefalutImpactGruopID 的主干。
        if (src.npcCate == 3) {
            cfg.impactType = GameUnit.ImpactType.ALL;
            cfg.impactGroup = GameUnit.ImpactGroup.ALL;
        } else {
            cfg.impactType = GameUnit.ImpactType.GROUP;

            // 特判：柱子
            if (src.eOT == 21016) {
                cfg.impactGroup = GameUnit.ImpactGroup.ZHUZI;
            } else if (src.npcCate == 2) {
                cfg.impactGroup = GameUnit.ImpactGroup.SOLDIER;
            } else if (src.npcCate == 1) {
                cfg.impactGroup = GameUnit.ImpactGroup.WILD;
            } else {
                cfg.impactGroup = GameUnit.ImpactGroup.NONE;
            }
        }

        return new ParsedNpcCfg(src.eOT, cfg);
    }

    private boolean collectDownComposeSlots(Hero hero,
        GoodsBuyConfig cfg,
        Set<Integer> consumeSlots,
        Set<Integer> visitingTypeIds) {
        if (hero == null || cfg == null || !visitingTypeIds.add(cfg.goodsTypeId)) {
            return false;
        }

        boolean found = false;
        if (cfg.downChild1Type > 0) {
            found |= collectDownComposeChild(hero, cfg.downChild1Type, consumeSlots, visitingTypeIds);
        }
        if (cfg.downChild2Type > 0) {
            found |= collectDownComposeChild(hero, cfg.downChild2Type, consumeSlots, visitingTypeIds);
        }
        visitingTypeIds.remove(cfg.goodsTypeId);
        return found;
    }

    private boolean collectDownComposeChild(Hero hero,
        int childTypeId,
        Set<Integer> consumeSlots,
        Set<Integer> visitingTypeIds) {
        if (hero == null || childTypeId <= 0) {
            return false;
        }

        int slot = findGoodsSlot(hero, childTypeId, consumeSlots);
        if (slot >= 0) {
            consumeSlots.add(slot);
            return true;
        }

        GoodsBuyConfig childCfg = getGoodsBuyConfig(childTypeId);
        return childCfg != null && collectDownComposeSlots(hero, childCfg, consumeSlots, visitingTypeIds);
    }

    private GoodsBuyConfig tryUpCompose(Hero hero,
        GoodsBuyConfig cfg,
        Set<Integer> consumeSlots,
        Set<Integer> visitingTypeIds) {
        if (hero == null
            || cfg == null
            || cfg.upComposeList == null
            || cfg.upComposeList.isEmpty()
            || !visitingTypeIds.add(cfg.goodsTypeId)) {
            return null;
        }

        for (GoodsComposeUpConfig upCfg : cfg.upComposeList) {
            if (upCfg == null || upCfg.parentTypeId <= 0 || upCfg.brotherTypeId <= 0) {
                continue;
            }

            int brotherSlot = findGoodsSlot(hero, upCfg.brotherTypeId, consumeSlots);
            if (brotherSlot < 0) {
                continue;
            }

            GoodsBuyConfig parentCfg = getGoodsBuyConfig(upCfg.parentTypeId);
            if (parentCfg == null || parentCfg.combineCpCost > 0) {
                continue;
            }

            consumeSlots.add(brotherSlot);
            GoodsBuyConfig nextCfg = tryUpCompose(hero, parentCfg, consumeSlots, visitingTypeIds);
            visitingTypeIds.remove(cfg.goodsTypeId);
            return nextCfg != null ? nextCfg : parentCfg;
        }

        visitingTypeIds.remove(cfg.goodsTypeId);
        return null;
    }

    private int calculateConsumedGoodsCost(Hero hero, Set<Integer> consumeSlots) {
        if (hero == null || consumeSlots == null || consumeSlots.isEmpty()) {
            return 0;
        }

        int reducedCp = 0;
        for (Integer slot : consumeSlots) {
            if (slot == null || slot < 0 || slot >= hero.getGoodsSlotSize()) {
                continue;
            }

            GoodsBuyConfig cfg = getGoodsBuyConfig(hero.getGoodsTypeIdAt(slot));

            if (cfg != null) {
                reducedCp += Math.max(0, cfg.cpCost);
            }
        }
        return reducedCp;
    }

    private int findGoodsSlot(Hero hero, int goodsTypeId, Set<Integer> excludedSlots) {
        if (hero == null || goodsTypeId <= 0) {
            return -1;
        }

        for (int i = 0; i < hero.getGoodsSlotSize(); i++) {
            if (excludedSlots != null && excludedSlots.contains(i)) {
                continue;
            }
            if (hero.getGoodsTypeIdAt(i) == goodsTypeId && hero.getGoodsCountAt(i) > 0) {

                return i;
            }
        }
        return -1;
    }

    private static final int FIGHT_PROPERTY_FIELD_COUNT = 20;

    /** SFightProperty → int[20]，字段顺序与 C++ struct 一致（见 SFightProperty 的类注释） */
    private static int[] toFightPropertyArray(SFightProperty src) {
        int[] target = new int[FIGHT_PROPERTY_FIELD_COUNT];
        if (src == null) {
            return target;
        }
        target[0] = src.phyAttPower;
        target[1] = src.magicAttPower;
        target[2] = src.phyDefAbility;
        target[3] = src.magicDefAbility;
        target[4] = src.moveSpeed;
        target[5] = src.attackSpeed;
        target[6] = src.attackDist;
        target[7] = src.maxHP;
        target[8] = src.maxMP;
        target[9] = src.hpRecover;
        target[10] = src.mpRecover;
        target[11] = src.reliveSecond;
        target[12] = src.criPersent;
        target[13] = src.criHarm;
        target[14] = src.cpRecover;
        target[15] = src.dizzinessCounter;
        target[16] = src.silenceCounter;
        target[17] = src.disarmCounter;
        target[18] = src.restrainCounter;
        target[19] = src.invisibleCounter;
        return target;
    }

    /** float[3] → Vector3（配置加载阶段已做过 /1000，值与 C++ struct 中一致） */
    private static Vector3 toVector3(float[] src) {
        if (src == null || src.length < 3) {
            return new Vector3(0, 0, 0);
        }
        return new Vector3(src[0], src[1], src[2]);
    }

    private static double toWorldRadius(int collideRadiusRaw) {
        if (collideRadiusRaw <= 0) {
            return 0.0;
        }
        return collideRadiusRaw / 100.0;
    }
}
