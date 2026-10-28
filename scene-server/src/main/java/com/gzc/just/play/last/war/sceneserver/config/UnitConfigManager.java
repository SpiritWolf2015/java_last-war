package com.gzc.just.play.last.war.sceneserver.config;

import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.google.protobuf.ByteString;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;
import java.util.concurrent.ConcurrentHashMap;



/**
 * 单位配置管理器（迁移中间态）：承载单位体型/碰撞/视野等“非技能类”配置。
 * <p>
 * 目标：逐步替换 {@link GameUnit} / {@link com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession}
 * 中对碰撞半径与碰撞组的硬编码近似，使其可以按 C++ 配置表对齐。
 * <p>
 * 说明：当前仅提供内存注册（供测试/增量接入使用）；后续可接入配置下行或文件加载。
 */
@Component
public class UnitConfigManager {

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

        // 3.3: SHeroCfg / SNPCCfg full fields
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

        private int fightPropertyAt(int index) {
            return (baseFp != null && index >= 0 && index < baseFp.length) ? baseFp[index] : 0;
        }

        public UnitConfig() {
        }

        public UnitConfig(double collisionRadius, GameUnit.ImpactType impactType, GameUnit.ImpactGroup impactGroup, long visibilityRange) {
            this.collisionRadius = collisionRadius;
            this.impactType = impactType;
            this.impactGroup = impactGroup;
            this.visibilityRange = visibilityRange;
        }
    }

    public enum GoodsCostType {
        INVALID(0),
        PERSONAL(1),
        TEAM(2);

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
            unit.setCollisionRadius(cfg.collisionRadius);
        }
        if (cfg.impactType != null) {
            unit.setImpactType(cfg.impactType);
        }
        if (cfg.impactGroup != null) {
            unit.setImpactGroupId(cfg.impactGroup);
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
            int cfgMoveSpeed = cfg.getBaseMoveSpeed();
            if (cfgMoveSpeed > 0) {
                // moveSpeed 是「当前生效速度」，speed 是「基础速度」；两者都要覆盖，
                // 否则 moveToPositionWithPath 里的 Math.min(speed, this.speed) 仍会被旧值压住。
                npc.setSpeed(cfgMoveSpeed);
                npc.setMoveSpeed(cfgMoveSpeed);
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


    /**
     * 对齐 C++：CS 下发 `NotifyHeroCfgList`，cfg[i] 为二进制 struct `SHeroCfg` 的内存镜像。
     * <p>
     * 当前只落地“碰撞参数”：heroTypeId + collideRadius。
     */
    /** 机器人可选英雄池的 eOT 区间（C++ AddHeroCfg：eOT >= 10000 && eOT < 15000） */
    private static final int ROBOT_HERO_EOT_MIN = 10000;
    private static final int ROBOT_HERO_EOT_MAX = 15000;

    /** GetRobotUseHeroVec 的等价物：AI 选英雄时从这个池里取 */
    private final java.util.List<Integer> robotChooseHeroList = new java.util.ArrayList<>();

    public java.util.List<Integer> getRobotChooseHeroList() {
        return java.util.List.copyOf(robotChooseHeroList);
    }

    public void loadHeroCfgList(CSToSS.NotifyHeroCfgList msg) {
        if (msg == null) {
            return;
        }

        // C++ 下发通常是全量表：这里按“全量覆盖”更新。
        heroCfgByTypeId.clear();
        robotChooseHeroList.clear();

        for (int i = 0; i < msg.getCfgCount(); i++) {
            ByteString raw = msg.getCfgBytes(i);
            UnitConfig cfg = parseHeroCfg(raw);
            if (cfg == null) {
                continue;
            }

            int heroTypeId = parseIntLE(raw, 0);
            if (heroTypeId <= 0) {
                continue;
            }

            registerHeroConfig(heroTypeId, cfg);

            // 移植 C++ AddHeroCfg（SSCfgMgr.cpp:302）：该区间的英雄额外进入机器人可选英雄池
            if (heroTypeId >= ROBOT_HERO_EOT_MIN && heroTypeId < ROBOT_HERO_EOT_MAX) {
                robotChooseHeroList.add(heroTypeId);
            }
        }


        // 这里不打日志也可以；保持和其它 cfg manager 一致
        // log 由 handler/外层统一处理。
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

        for (int i = 0; i < msg.getCfgCount(); i++) {
            ByteString raw = msg.getCfgBytes(i);
            ParsedNpcCfg parsed = parseNpcCfg(raw);
            if (parsed == null || parsed.npcTypeId <= 0) {
                continue;
            }

            registerNpcConfig(parsed.npcTypeId, parsed.unitCfg);
        }


        // 同上：日志由 handler/外层统一处理。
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

        for (int i = 0; i < msg.getCfgCount(); i++) {
            ByteString raw = msg.getCfgBytes(i);
            ParsedGoodsCfg parsed = parseGoodsCfg(raw);
            if (parsed == null || parsed.goodsTypeId <= 0) {
                continue;
            }

            registerGoodsBuyConfig(parsed.goodsTypeId, parsed.goodsCfg);
        }
    }

    private static UnitConfig parseHeroCfg(ByteString raw) {

        if (raw == null) {
            return null;
        }
        // SHeroCfg:
        // - n32CollideRadius offset=196
        // - aun32SkillList offset=200 (7*4 bytes)
        // - aun32BuyItemList[32] 是结构体尾部字段（用于机器人 AI BuyItem）
        if (raw.size() < 200) {
            return null;
        }

        int collideRadiusRaw = parseIntLE(raw, 196);
        double radius = toWorldRadius(collideRadiusRaw);

        UnitConfig cfg = new UnitConfig();
        cfg.collisionRadius = radius;
        if (raw.size() >= HERO_CFG_SIZE) {
            cfg.magicCate = parseIntLE(raw, 16);
            cfg.attackWay = parseIntLE(raw, 20);
            cfg.baseExp = parseIntLE(raw, 24);
            cfg.expGrowth = parseIntLE(raw, 28);
            readFightProperty(raw, 32, cfg.baseFp);
            readFightProperty(raw, 112, cfg.growthFp);
            cfg.cpRecover = parseIntLE(raw, 192);
            int[] passives = new int[3];
            for (int i = 0; i < passives.length; i++) {
                passives[i] = parseIntLE(raw, 228 + i * 4);
            }
            cfg.heroPassiveSkillList = passives;
        }
        // 对齐 C++：英雄默认 GROUP + HERO 组
        cfg.impactType = GameUnit.ImpactType.GROUP;
        cfg.impactGroup = GameUnit.ImpactGroup.HERO;

        // 解析英雄技能槽（C++ c_n32MaxHeroSkillNum = 7）
        if (raw.size() >= 200 + 7 * 4) {
            int[] skills = new int[7];
            for (int i = 0; i < skills.length; i++) {
                skills[i] = parseIntLE(raw, 200 + i * 4);
            }
            cfg.heroSkillList = skills;
        }

        // 对齐 C++ SHeroCfg：`aun32BuyItemList[32]` 前就是 `cEmitPos/cOnHitPos` 两个 `CVector3D`。
        if (raw.size() >= 32 * 4 + 24) {
            int buyOffset = raw.size() - 32 * 4;
            cfg.emitPosOffset = parseVector3LE(raw, buyOffset - 24);
            cfg.onHitPosOffset = parseVector3LE(raw, buyOffset - 12);
        }

        // 解析购买序列（结构体尾部，避免硬编码 offset）
        if (raw.size() >= 32 * 4) {
            int buyOffset = raw.size() - 32 * 4;
            int[] buy = new int[32];
            for (int i = 0; i < buy.length; i++) {
                buy[i] = parseIntLE(raw, buyOffset + i * 4);
            }
            cfg.buyItemList = buy;
        }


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

    private static ParsedGoodsCfg parseGoodsCfg(ByteString raw) {
        if (raw == null) {
            return null;
        }
        // SGoodsCfg（32-bit 对齐）当前解析购买链与运行态所需字段：
        // - eOT offset=4
        // - sGoodsEffect[10] offset=12 + i * 12
        // - n32UseTimes offset=132
        // - bUsedDestory offset=136
        // - un32SkillID offset=140
        // - lun32PassiveSkillID[16] offset=144 + i * 4
        // - bUsedAfterBuyed offset=208
        // - bUniqueID offset=216
        // - n32OverlapTimes offset=220
        // - n32CPCostType offset=224
        // - n32CPCost offset=228
        // - un32UniqueTypeID offset=236
        // - n32CombineCPCost offset=240
        // - sGoodsCompose.sDownInfo offset=244 / 248
        // - sGoodsCompose.sUpInfo[10] offset=252 + i * 8
        // - bIfCanBuyWhenDeath offset=332


        if (raw.size() <= 332) {
            return null;
        }

        int goodsTypeId = parseIntLE(raw, 4);
        if (goodsTypeId <= 0) {
            return null;
        }

        GoodsBuyConfig cfg = new GoodsBuyConfig();
        cfg.goodsTypeId = goodsTypeId;
        for (int i = 0; i < 10; i++) {
            GoodsEffectConfig effectCfg = new GoodsEffectConfig();
            effectCfg.attrType = parseIntLE(raw, 12 + i * 12);
            effectCfg.value = parseIntLE(raw, 16 + i * 12);
            effectCfg.percent = parseIntLE(raw, 20 + i * 12);
            if (effectCfg.attrType <= 0 || (effectCfg.value == 0 && effectCfg.percent == 0)) {
                continue;
            }
            cfg.effects.add(effectCfg);
        }
        cfg.useTimes = parseIntLE(raw, 132);
        cfg.usedDestroy = parseBooleanLE(raw, 136);
        cfg.skillId = Math.max(0, parseIntLE(raw, 140));
        for (int i = 0; i < 16; i++) {
            int passiveSkillId = Math.max(0, parseIntLE(raw, 144 + i * 4));
            if (passiveSkillId > 0) {
                cfg.passiveSkillIds.add(passiveSkillId);
            }
        }
        cfg.usedAfterBuyed = parseBooleanLE(raw, 208);
        cfg.uniqueId = parseBooleanLE(raw, 216);
        cfg.overlapTimes = Math.max(1, parseIntLE(raw, 220));
        cfg.cpCostType = parseIntLE(raw, 224);
        cfg.cpCost = Math.max(0, parseIntLE(raw, 228));
        cfg.uniqueTypeId = Math.max(0, parseIntLE(raw, 236));
        cfg.combineCpCost = Math.max(0, parseIntLE(raw, 240));
        cfg.downChild1Type = Math.max(0, parseIntLE(raw, 244));
        cfg.downChild2Type = Math.max(0, parseIntLE(raw, 248));
        cfg.canBuyWhenDead = parseBooleanLE(raw, 332);

        for (int i = 0; i < 10; i++) {
            int parentTypeId = Math.max(0, parseIntLE(raw, 252 + i * 8));
            int brotherTypeId = Math.max(0, parseIntLE(raw, 256 + i * 8));
            if (parentTypeId <= 0 || brotherTypeId <= 0) {
                continue;
            }
            GoodsComposeUpConfig upCfg = new GoodsComposeUpConfig();
            upCfg.parentTypeId = parentTypeId;
            upCfg.brotherTypeId = brotherTypeId;
            cfg.upComposeList.add(upCfg);
        }

        return new ParsedGoodsCfg(goodsTypeId, cfg);
    }


    private static final class ParsedNpcCfg {
        final int npcTypeId;
        final UnitConfig unitCfg;

        private ParsedNpcCfg(int npcTypeId, UnitConfig unitCfg) {
            this.npcTypeId = npcTypeId;
            this.unitCfg = unitCfg;
        }
    }

    private static ParsedNpcCfg parseNpcCfg(ByteString raw) {

        if (raw == null) {
            return null;
        }
        // SNPCCfg:
        // - eOT offset=0
        // - eNPCCate offset=16
        // - eNPCCateChild offset=20
        // - n32ConsumeCP offset=140
        // - n32CollideRadius offset=148
        // - aun32SkillList[1] offset=156
        if (raw.size() < 152) {
            return null;
        }

        int npcTypeId = parseIntLE(raw, 0);
        int npcCate = parseIntLE(raw, 16);
        int npcCateChild = parseIntLE(raw, 20);
        int absorbConsumeCp = raw.size() >= 144 ? Math.max(0, parseIntLE(raw, 140)) : 0;
        int collideRadiusRaw = parseIntLE(raw, 148);
        int absorbSkillId = raw.size() >= 160 ? Math.max(0, parseIntLE(raw, 156)) : 0;

        UnitConfig cfg = new UnitConfig();
        cfg.collisionRadius = toWorldRadius(collideRadiusRaw);
        cfg.npcCate = npcCate;
        cfg.npcCateChild = npcCateChild;
        if (raw.size() >= NPC_CFG_SIZE) {
            cfg.race = parseIntLE(raw, 4);
            cfg.magicCate = parseIntLE(raw, 12);
            cfg.aiCate = parseIntLE(raw, 28);
            cfg.aiTarId = parseIntLE(raw, 32);
            cfg.pursueDist = parseIntLE(raw, 36);
            cfg.guardDist = parseIntLE(raw, 40);
            cfg.attMode = parseIntLE(raw, 44);
            cfg.attackWay = parseIntLE(raw, 48);
            readFightProperty(raw, 52, cfg.baseFp);
            cfg.gotExp = parseIntLE(raw, 132);
            cfg.killGotCp = parseIntLE(raw, 136);
            cfg.canControl = parseIntLE(raw, 144) != 0;
            int[] npcSkills = new int[5];
            for (int i = 0; i < npcSkills.length; i++) {
                npcSkills[i] = parseIntLE(raw, 152 + i * 4);
            }
            cfg.npcSkillList = npcSkills;
            int[] npcPassives = new int[16];
            for (int i = 0; i < npcPassives.length; i++) {
                npcPassives[i] = parseIntLE(raw, 172 + i * 4);
            }
            cfg.npcPassiveSkillIds = npcPassives;
            cfg.campId = parseIntLE(raw, 236);
            cfg.shopId = parseIntLE(raw, 240);
            cfg.wmGroupCate = parseIntLE(raw, 244);
            cfg.locked = parseIntLE(raw, 460) != 0;
        }

        cfg.absorbConsumeCp = absorbConsumeCp;
        cfg.absorbSkillId = absorbSkillId;

        // 对齐 C++ ChangeFPInAbsorb：解析 n32ConsumePer[eEffectCate_Restrain+1] 和 n32AbsorbAttriChange[eEffectCate_Restrain+1]
        // eEffectCate_Restrain=22, 数组大小=23, 每元素4字节
        // 偏移计算：aun32SkillList[5]=20B(156-176) + lun32PassiveSkillID[16]=64B(176-240) + n32CampID(4B) + un32ShopID(4B) + eWMGroupCate(4B) = 252
        final int ABSORB_FP_ARRAY_SIZE = 23;
        final int ABSORB_FP_CONSUME_PER_OFFSET = 252;
        final int ABSORB_FP_ATTRI_CHANGE_OFFSET = 344;
        if (raw.size() >= ABSORB_FP_ATTRI_CHANGE_OFFSET + ABSORB_FP_ARRAY_SIZE * 4) {
            for (int i = 0; i < ABSORB_FP_ARRAY_SIZE; i++) {
                int changeNum = parseIntLE(raw, ABSORB_FP_ATTRI_CHANGE_OFFSET + i * 4);
                int percent = parseIntLE(raw, ABSORB_FP_CONSUME_PER_OFFSET + i * 4);
                if (changeNum != 0 || percent != 0) {
                    AbsorbFpEntry entry = new AbsorbFpEntry();
                    entry.effectCate = i;
                    entry.changeNum = changeNum;
                    entry.percent = percent;
                    cfg.absorbFpEntries.add(entry);
                }
            }
        }

        if (raw.size() >= 460) {
            cfg.emitPosOffset = parseVector3LE(raw, 436);
            cfg.onHitPosOffset = parseVector3LE(raw, 448);
        }

        // ENPCCate: 1=WideAnimal, 2=Solider, 3=Building

        // 对齐 C++ SSNPC::GetImpactType/GetDefalutImpactGruopID 的主干。
        if (npcCate == 3) {
            cfg.impactType = GameUnit.ImpactType.ALL;
            cfg.impactGroup = GameUnit.ImpactGroup.ALL;
        } else {
            cfg.impactType = GameUnit.ImpactType.GROUP;

            // 特判：柱子
            if (npcTypeId == 21016) {
                cfg.impactGroup = GameUnit.ImpactGroup.ZHUZI;
            } else if (npcCate == 2) {
                cfg.impactGroup = GameUnit.ImpactGroup.SOLDIER;
            } else if (npcCate == 1) {
                cfg.impactGroup = GameUnit.ImpactGroup.WILD;
            } else {
                cfg.impactGroup = GameUnit.ImpactGroup.NONE;
            }
        }

        return new ParsedNpcCfg(npcTypeId, cfg);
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

    private static boolean parseBooleanLE(ByteString raw, int offset) {
        return raw != null && offset >= 0 && raw.size() >= offset + 4 && parseIntLE(raw, offset) != 0;
    }

    private static Vector3 parseVector3LE(ByteString raw, int offset) {
        if (raw == null || offset < 0 || raw.size() < offset + 12) {
            return new Vector3(0, 0, 0);
        }
        return new Vector3(
                parseFloatLE(raw, offset),
                parseFloatLE(raw, offset + 4),
                parseFloatLE(raw, offset + 8));
    }

    private static float parseFloatLE(ByteString raw, int offset) {
        ByteBuffer buf = raw.asReadOnlyByteBuffer().order(ByteOrder.LITTLE_ENDIAN);
        return buf.getFloat(offset);
    }

    private static final int HERO_CFG_SIZE = 392;
    private static final int NPC_CFG_SIZE = 464;
    private static final int FIGHT_PROPERTY_FIELD_COUNT = 20;

    private static void readFightProperty(ByteString raw, int offset, int[] target) {
        for (int i = 0; i < FIGHT_PROPERTY_FIELD_COUNT && i < target.length; i++) {
            target[i] = parseIntLE(raw, offset + i * 4);
        }
    }

    private static int parseIntLE(ByteString raw, int offset) {
        ByteBuffer buf = raw.asReadOnlyByteBuffer().order(ByteOrder.LITTLE_ENDIAN);
        return buf.getInt(offset);
    }


    /**

     * C++ 配置表中的 collideRadius 多为 50/70/150... 更像“厘米”；Java 坐标系当前按 1.0=1m 验收。
     */
    private static double toWorldRadius(int collideRadiusRaw) {
        if (collideRadiusRaw <= 0) {
            return 0.0;
        }
        return collideRadiusRaw / 100.0;
    }
}

