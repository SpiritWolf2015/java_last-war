package com.gzc.just.play.last.war.sceneserver.config;

import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.google.protobuf.ByteString;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;


/**
 * 单位配置管理器（迁移中间态）：承载单位体型/碰撞/视野等“非技能类”配置。
 * <p>
 * 目标：逐步替换 {@link GameUnit} / {@link com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession}
 * 中对碰撞半径与碰撞组的硬编码近似，使其可以按 C++ 配置表对齐。
 * <p>
 * 说明：当前仅提供内存注册（供测试/增量接入使用）；后续可接入配置下行或文件加载。
 */
public class UnitConfigManager {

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

        // ==================== HeroCfg 扩展（机器人 AI：PrepareSkill/BuyItem） ====================


        // 对齐 C++ `SHeroCfg`：仅解析“机器人需要的子集”。
        // - heroSkillList：aun32SkillList[c_n32MaxHeroSkillNum]（C++ 为 7）
        // - buyItemList：aun32BuyItemList[32]
        public int[] heroSkillList;
        public int[] buyItemList;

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

    public static final class GoodsBuyConfig {
        public int goodsTypeId;
        public int cpCostType;
        public int cpCost;
        public boolean canBuyWhenDead;
    }


    private static final UnitConfigManager INSTANCE = new UnitConfigManager();

    public static UnitConfigManager getInstance() {
        return INSTANCE;
    }

    private final Map<Integer, UnitConfig> heroCfgByTypeId = new ConcurrentHashMap<>();
    private final Map<Integer, UnitConfig> npcCfgByTypeId = new ConcurrentHashMap<>();
    private final Map<Integer, GoodsBuyConfig> goodsCfgByTypeId = new ConcurrentHashMap<>();
    private final Map<GameObjectType, UnitConfig> defaultCfgByObjType = new ConcurrentHashMap<>();


    private UnitConfigManager() {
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

    public GoodsCostType getGoodsBuyCostType(int goodsTypeId) {
        GoodsBuyConfig cfg = getGoodsBuyConfig(goodsTypeId);
        return cfg != null ? GoodsCostType.fromCode(cfg.cpCostType) : GoodsCostType.INVALID;
    }

    public boolean canBuyGoodsWhenDead(int goodsTypeId) {
        GoodsBuyConfig cfg = getGoodsBuyConfig(goodsTypeId);
        return cfg != null && cfg.canBuyWhenDead;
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
    public void loadHeroCfgList(CSToSS.NotifyHeroCfgList msg) {
        if (msg == null) {
            return;
        }

        // C++ 下发通常是全量表：这里按“全量覆盖”更新。
        heroCfgByTypeId.clear();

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
     * 当前只落地 BuyItem/AskBuyGoods 所需的最小子集：goodsTypeId(eOT) + n32CPCostType + n32CPCost + bIfCanBuyWhenDeath。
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
        // SGoodsCfg（32-bit 对齐）当前只解析 BuyItem 所需的最小子集：
        // - eOT offset=4（客户端/AskBuyGoods 的 typeId 口径）
        // - n32CPCostType offset=224
        // - n32CPCost offset=228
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
        cfg.cpCostType = parseIntLE(raw, 224);
        cfg.cpCost = Math.max(0, parseIntLE(raw, 228));
        cfg.canBuyWhenDead = raw.byteAt(332) != 0;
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
        cfg.absorbConsumeCp = absorbConsumeCp;
        cfg.absorbSkillId = absorbSkillId;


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

