package com.gzc.just.play.last.war.centralserver.config.cs;

import com.gzc.just.play.last.war.common.config.cs.SFightProperty;
import com.gzc.just.play.last.war.common.config.cs.SGoodsCfg;
import com.gzc.just.play.last.war.common.config.cs.SHeroCfg;
import com.gzc.just.play.last.war.common.config.cs.SNPCCfg;
import com.gzc.just.play.last.war.common.config.cs.SRobotAICfg;
import com.gzc.just.play.last.war.common.config.cs.SRobotAIPathCfg;
import com.gzc.just.play.last.war.common.config.cs.SShopCfg;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * CS→SS 配置下发的 struct 编解码器（对应 C++ FillStrOfCfg 的内存布局）。
 *
 * 规则：
 * - 小端（x86/x64 Windows）；
 * - 每条 cfg 定长 sizeof(struct)，padding 显式写 0，解析时显式跳过，不依赖 padding 取值；
 * - offset 与 SceneServer 现有解析保持一致（见 UnitConfigManager.parseHeroCfg / parseNpcCfg /
 *   parseGoodsCfg 的 offset 注释），避免编解码两端漂移；
 * - 新增字段必须在这里显式登记 offset，禁止依赖 Java 类字段顺序推导。
 */
public final class CsCfgCodecs {

    // ---------------------------------------------------------------- SHeroCfg

    /** C++ 中 sizeof(SHeroCfg) 的大小 */
    public static final int HERO_CFG_SIZE = 392;
    private static final int HERO_EOT = 0;
    private static final int HERO_COST = 8;
    private static final int HERO_MAGIC_CATE = 16;
    private static final int HERO_ATTACK_WAY = 20;
    private static final int HERO_BASE_EXP = 24;
    private static final int HERO_EXP_GROWTH = 28;
    private static final int HERO_BASE_FP = 32;
    private static final int HERO_GROWTH_FP = 112;
    private static final int HERO_CP_RECOVER = 192;
    private static final int HERO_COLLIDE_RADIUS = 196;
    private static final int HERO_SKILL_LIST = 200;
    private static final int HERO_PASSITIVE_SKILL_LIST = 228;
    private static final int HERO_EMIT_POS = 240;
    private static final int HERO_ON_HIT_POS = 252;
    private static final int HERO_BUY_ITEM_LIST = 264;

    public static byte[] encodeHero(SHeroCfg cfg) {
        ByteBuffer buf = buffer(HERO_CFG_SIZE);
        buf.putInt(HERO_EOT, cfg.eOT);
        buf.putLong(HERO_COST, cfg.n64Cost);
        buf.putInt(HERO_MAGIC_CATE, cfg.magicCate);
        buf.putInt(HERO_ATTACK_WAY, cfg.attackWay);
        buf.putInt(HERO_BASE_EXP, cfg.baseExp);
        buf.putInt(HERO_EXP_GROWTH, cfg.expGrowth);
        putFightProperty(buf, HERO_BASE_FP, cfg.baseFP);
        putFightProperty(buf, HERO_GROWTH_FP, cfg.growthFP);
        buf.putInt(HERO_CP_RECOVER, cfg.cpRecover);
        buf.putInt(HERO_COLLIDE_RADIUS, cfg.collideRadius);
        putIntArray(buf, HERO_SKILL_LIST, cfg.skillList);
        putIntArray(buf, HERO_PASSITIVE_SKILL_LIST, cfg.passitiveSkillList);
        putVector3(buf, HERO_EMIT_POS, cfg.emitPos);
        putVector3(buf, HERO_ON_HIT_POS, cfg.onHitPos);
        putIntArray(buf, HERO_BUY_ITEM_LIST, cfg.buyItemList);
        return buf.array();
    }

    public static SHeroCfg decodeHero(byte[] data) {
        if (data == null || data.length < HERO_CFG_SIZE) {
            return null;
        }
        ByteBuffer buf = wrap(data);
        SHeroCfg cfg = new SHeroCfg();
        cfg.eOT = buf.getInt(HERO_EOT);
        cfg.n64Cost = buf.getLong(HERO_COST);
        cfg.magicCate = buf.getInt(HERO_MAGIC_CATE);
        cfg.attackWay = buf.getInt(HERO_ATTACK_WAY);
        cfg.baseExp = buf.getInt(HERO_BASE_EXP);
        cfg.expGrowth = buf.getInt(HERO_EXP_GROWTH);
        readFightProperty(buf, HERO_BASE_FP, cfg.baseFP);
        readFightProperty(buf, HERO_GROWTH_FP, cfg.growthFP);
        cfg.cpRecover = buf.getInt(HERO_CP_RECOVER);
        cfg.collideRadius = buf.getInt(HERO_COLLIDE_RADIUS);
        readIntArray(buf, HERO_SKILL_LIST, cfg.skillList);
        readIntArray(buf, HERO_PASSITIVE_SKILL_LIST, cfg.passitiveSkillList);
        readVector3(buf, HERO_EMIT_POS, cfg.emitPos);
        readVector3(buf, HERO_ON_HIT_POS, cfg.onHitPos);
        readIntArray(buf, HERO_BUY_ITEM_LIST, cfg.buyItemList);
        return cfg;
    }

    // ----------------------------------------------------------------- SNPCCfg

    /** C++ sizeof(SNPCCfg)（含尾部对齐） */
    public static final int NPC_CFG_SIZE = 464;
    private static final int NPC_EOT = 0;
    private static final int NPC_RACE = 4;
    private static final int NPC_ATTENDANT_CATE = 8;
    private static final int NPC_MAGIC_CATE = 12;
    private static final int NPC_CATE = 16;
    private static final int NPC_CATE_CHILD = 20;
    private static final int NPC_ATTACK_DIST = 24;
    private static final int NPC_AI_CATE = 28;
    private static final int NPC_AI_TAR_ID = 32;
    private static final int NPC_PURSUE_DIST = 36;
    private static final int NPC_GUARD_DIST = 40;
    private static final int NPC_ATT_MODE = 44;
    private static final int NPC_ATTACK_WAY = 48;
    private static final int NPC_BASE_FP = 52;
    private static final int NPC_GOT_EXP = 132;
    private static final int NPC_KILL_GOT_CP = 136;
    private static final int NPC_CONSUME_CP = 140;
    private static final int NPC_IF_CAN_CONTROL = 144;
    private static final int NPC_COLLIDE_RADIUS = 148;
    private static final int NPC_SKILL_LIST = 152;
    private static final int NPC_PASSIVE_SKILL_ID = 172;
    private static final int NPC_CAMP_ID = 236;
    private static final int NPC_SHOP_ID = 240;
    private static final int NPC_WM_GROUP_CATE = 244;
    /** 与 SceneServer 现有解析一致（UnitConfigManager.ABSORB_FP_CONSUME_PER_OFFSET） */
    private static final int NPC_CONSUME_PER = 252;
    /** 与 SceneServer 现有解析一致（UnitConfigManager.ABSORB_FP_ATTRI_CHANGE_OFFSET） */
    private static final int NPC_ABSORB_ATTRI_CHANGE = 344;
    private static final int NPC_EMIT_POS = 436;
    private static final int NPC_ON_HIT_POS = 448;
    private static final int NPC_IS_LOCKED = 460;

    public static byte[] encodeNpc(SNPCCfg cfg) {
        ByteBuffer buf = buffer(NPC_CFG_SIZE);
        buf.putInt(NPC_EOT, cfg.eOT);
        buf.putInt(NPC_RACE, cfg.race);
        buf.putInt(NPC_ATTENDANT_CATE, cfg.attendantCate);
        buf.putInt(NPC_MAGIC_CATE, cfg.magicCate);
        buf.putInt(NPC_CATE, cfg.npcCate);
        buf.putInt(NPC_CATE_CHILD, cfg.npcCateChild);
        buf.putInt(NPC_ATTACK_DIST, cfg.baseFP.attackDist);
        buf.putInt(NPC_AI_CATE, cfg.aiCate);
        buf.putInt(NPC_AI_TAR_ID, cfg.aiTarID);
        buf.putInt(NPC_PURSUE_DIST, cfg.pursueDist);
        buf.putInt(NPC_GUARD_DIST, cfg.guardDist);
        buf.putInt(NPC_ATT_MODE, cfg.attMode);
        buf.putInt(NPC_ATTACK_WAY, cfg.attackWay);
        putFightProperty(buf, NPC_BASE_FP, cfg.baseFP);
        buf.putInt(NPC_GOT_EXP, cfg.gotExp);
        buf.putInt(NPC_KILL_GOT_CP, cfg.killGotCP);
        buf.putInt(NPC_CONSUME_CP, cfg.consumeCP);
        buf.put(NPC_IF_CAN_CONTROL, (byte) (cfg.ifCanControl ? 1 : 0));
        buf.putInt(NPC_COLLIDE_RADIUS, cfg.collideRadius);
        putIntArray(buf, NPC_SKILL_LIST, cfg.skillList);
        putIntArray(buf, NPC_PASSIVE_SKILL_ID, cfg.passiveSkillID);
        buf.putInt(NPC_CAMP_ID, cfg.campID);
        buf.putInt(NPC_SHOP_ID, cfg.shopID);
        buf.putInt(NPC_WM_GROUP_CATE, cfg.wmGroupCate);
        putIntArray(buf, NPC_CONSUME_PER, cfg.consumePer);
        putIntArray(buf, NPC_ABSORB_ATTRI_CHANGE, cfg.absorbAttriChange);
        putVector3(buf, NPC_EMIT_POS, cfg.emitPos);
        putVector3(buf, NPC_ON_HIT_POS, cfg.onHitPos);
        buf.put(NPC_IS_LOCKED, (byte) (cfg.isLocked ? 1 : 0));
        return buf.array();
    }

    public static SNPCCfg decodeNpc(byte[] data) {
        if (data == null || data.length < NPC_CFG_SIZE) {
            return null;
        }
        ByteBuffer buf = wrap(data);
        SNPCCfg cfg = new SNPCCfg();
        cfg.eOT = buf.getInt(NPC_EOT);
        cfg.race = buf.getInt(NPC_RACE);
        cfg.attendantCate = buf.getInt(NPC_ATTENDANT_CATE);
        cfg.magicCate = buf.getInt(NPC_MAGIC_CATE);
        cfg.npcCate = buf.getInt(NPC_CATE);
        cfg.npcCateChild = buf.getInt(NPC_CATE_CHILD);
        cfg.baseFP.attackDist = buf.getInt(NPC_ATTACK_DIST);
        cfg.aiCate = buf.getInt(NPC_AI_CATE);
        cfg.aiTarID = buf.getInt(NPC_AI_TAR_ID);
        cfg.pursueDist = buf.getInt(NPC_PURSUE_DIST);
        cfg.guardDist = buf.getInt(NPC_GUARD_DIST);
        cfg.attMode = buf.getInt(NPC_ATT_MODE);
        cfg.attackWay = buf.getInt(NPC_ATTACK_WAY);
        readFightProperty(buf, NPC_BASE_FP, cfg.baseFP);
        cfg.gotExp = buf.getInt(NPC_GOT_EXP);
        cfg.killGotCP = buf.getInt(NPC_KILL_GOT_CP);
        cfg.consumeCP = buf.getInt(NPC_CONSUME_CP);
        cfg.ifCanControl = buf.get(NPC_IF_CAN_CONTROL) != 0;
        cfg.collideRadius = buf.getInt(NPC_COLLIDE_RADIUS);
        readIntArray(buf, NPC_SKILL_LIST, cfg.skillList);
        readIntArray(buf, NPC_PASSIVE_SKILL_ID, cfg.passiveSkillID);
        cfg.campID = buf.getInt(NPC_CAMP_ID);
        cfg.shopID = buf.getInt(NPC_SHOP_ID);
        cfg.wmGroupCate = buf.getInt(NPC_WM_GROUP_CATE);
        readIntArray(buf, NPC_CONSUME_PER, cfg.consumePer);
        readIntArray(buf, NPC_ABSORB_ATTRI_CHANGE, cfg.absorbAttriChange);
        readVector3(buf, NPC_EMIT_POS, cfg.emitPos);
        readVector3(buf, NPC_ON_HIT_POS, cfg.onHitPos);
        cfg.isLocked = buf.get(NPC_IS_LOCKED) != 0;
        return cfg;
    }

    // --------------------------------------------------------------- SGoodsCfg

    /** C++ 中 sizeof(SGoodsCfg) 的大小 */
    public static final int GOODS_CFG_SIZE = 336;
    private static final int GOODS_ID = 0;
    private static final int GOODS_EOT = 4;
    private static final int GOODS_TYPE_ID = 8;
    private static final int GOODS_EFFECT = 12;
    private static final int GOODS_USE_TIMES = 132;
    private static final int GOODS_USED_DESTORY = 136;
    private static final int GOODS_SKILL_ID = 140;
    private static final int GOODS_PASSIVE_SKILL_ID = 144;
    private static final int GOODS_USED_AFTER_BUYED = 208;
    private static final int GOODS_CD_TIME = 212;
    private static final int GOODS_UNIQUE_ID = 216;
    private static final int GOODS_OVERLAP_TIMES = 220;
    private static final int GOODS_CP_COST_TYPE = 224;
    private static final int GOODS_CP_COST = 228;
    private static final int GOODS_FUNCTION_TYPE = 232;
    private static final int GOODS_UNIQUE_TYPE_ID = 236;
    private static final int GOODS_COMBINE_CP_COST = 240;
    private static final int GOODS_COMPOSE_DOWN = 244;
    private static final int GOODS_COMPOSE_UP = 252;
    private static final int GOODS_IF_CAN_BUY_WHEN_DEATH = 332;

    public static byte[] encodeGoods(SGoodsCfg cfg) {
        ByteBuffer buf = buffer(GOODS_CFG_SIZE);
        buf.putInt(GOODS_ID, cfg.goodsID);
        buf.putInt(GOODS_EOT, cfg.eOT);
        buf.put(GOODS_TYPE_ID, (byte) cfg.typeID);
        for (int i = 0; i < cfg.effectList.length; i++) {
            int base = GOODS_EFFECT + i * 12;
            buf.putInt(base, cfg.effectList[i].attr);
            buf.putInt(base + 4, cfg.effectList[i].val);
            buf.putInt(base + 8, cfg.effectList[i].percent);
        }
        buf.putInt(GOODS_USE_TIMES, cfg.useTimes);
        buf.put(GOODS_USED_DESTORY, (byte) (cfg.usedDestory ? 1 : 0));
        buf.putInt(GOODS_SKILL_ID, cfg.skillID);
        putIntArray(buf, GOODS_PASSIVE_SKILL_ID, cfg.passiveSkillID);
        buf.put(GOODS_USED_AFTER_BUYED, (byte) (cfg.usedAfterBuyed ? 1 : 0));
        buf.putInt(GOODS_CD_TIME, cfg.cdTime);
        buf.put(GOODS_UNIQUE_ID, (byte) (cfg.uniqueID ? 1 : 0));
        buf.putInt(GOODS_OVERLAP_TIMES, cfg.overlapTimes);
        buf.putInt(GOODS_CP_COST_TYPE, cfg.cpCostType);
        buf.putInt(GOODS_CP_COST, cfg.cpCost);
        buf.put(GOODS_FUNCTION_TYPE, (byte) cfg.functionType);
        buf.putInt(GOODS_UNIQUE_TYPE_ID, cfg.uniqueTypeID);
        buf.putInt(GOODS_COMBINE_CP_COST, cfg.combineCPCost);
        buf.putInt(GOODS_COMPOSE_DOWN, cfg.compose.child1Type);
        buf.putInt(GOODS_COMPOSE_DOWN + 4, cfg.compose.child2Type);
        for (int i = 0; i < cfg.compose.upInfo.length; i++) {
            int base = GOODS_COMPOSE_UP + i * 8;
            buf.putInt(base, cfg.compose.upInfo[i].parentType);
            buf.putInt(base + 4, cfg.compose.upInfo[i].brotherType);
        }
        buf.put(GOODS_IF_CAN_BUY_WHEN_DEATH, (byte) (cfg.ifCanBuyWhenDeath ? 1 : 0));
        return buf.array();
    }

    public static SGoodsCfg decodeGoods(byte[] data) {
        if (data == null || data.length < GOODS_CFG_SIZE) {
            return null;
        }
        ByteBuffer buf = wrap(data);
        SGoodsCfg cfg = new SGoodsCfg();
        cfg.goodsID = buf.getInt(GOODS_ID);
        cfg.eOT = buf.getInt(GOODS_EOT);
        cfg.typeID = buf.get(GOODS_TYPE_ID);
        for (int i = 0; i < cfg.effectList.length; i++) {
            int base = GOODS_EFFECT + i * 12;
            cfg.effectList[i].attr = buf.getInt(base);
            cfg.effectList[i].val = buf.getInt(base + 4);
            cfg.effectList[i].percent = buf.getInt(base + 8);
        }
        cfg.useTimes = buf.getInt(GOODS_USE_TIMES);
        cfg.usedDestory = buf.get(GOODS_USED_DESTORY) != 0;
        cfg.skillID = buf.getInt(GOODS_SKILL_ID);
        readIntArray(buf, GOODS_PASSIVE_SKILL_ID, cfg.passiveSkillID);
        cfg.usedAfterBuyed = buf.get(GOODS_USED_AFTER_BUYED) != 0;
        cfg.cdTime = buf.getInt(GOODS_CD_TIME);
        cfg.uniqueID = buf.get(GOODS_UNIQUE_ID) != 0;
        cfg.overlapTimes = buf.getInt(GOODS_OVERLAP_TIMES);
        cfg.cpCostType = buf.getInt(GOODS_CP_COST_TYPE);
        cfg.cpCost = buf.getInt(GOODS_CP_COST);
        cfg.functionType = buf.get(GOODS_FUNCTION_TYPE);
        cfg.uniqueTypeID = buf.getInt(GOODS_UNIQUE_TYPE_ID);
        cfg.combineCPCost = buf.getInt(GOODS_COMBINE_CP_COST);
        cfg.compose.child1Type = buf.getInt(GOODS_COMPOSE_DOWN);
        cfg.compose.child2Type = buf.getInt(GOODS_COMPOSE_DOWN + 4);
        for (int i = 0; i < cfg.compose.upInfo.length; i++) {
            int base = GOODS_COMPOSE_UP + i * 8;
            cfg.compose.upInfo[i].parentType = buf.getInt(base);
            cfg.compose.upInfo[i].brotherType = buf.getInt(base + 4);
        }
        cfg.ifCanBuyWhenDeath = buf.get(GOODS_IF_CAN_BUY_WHEN_DEATH) != 0;
        return cfg;
    }

    // ---------------------------------------------------------------- SShopCfg

    /** C++ sizeof(SShopCfg)：eOT + SGoodCPInfo[512]（每项 12 字节） */
    public static final int SHOP_CFG_SIZE = 4 + 512 * 12;
    private static final int SHOP_EOT = 0;
    private static final int SHOP_GOOD_CP_INFO = 4;

    public static byte[] encodeShop(SShopCfg cfg) {
        ByteBuffer buf = buffer(SHOP_CFG_SIZE);
        buf.putInt(SHOP_EOT, cfg.eOT);
        for (int i = 0; i < cfg.goodCPInfo.length; i++) {
            int base = SHOP_GOOD_CP_INFO + i * 12;
            buf.putInt(base, cfg.goodCPInfo[i].goodsID);
            buf.put(base + 4, (byte) cfg.goodCPInfo[i].cpType);
            buf.putInt(base + 8, cfg.goodCPInfo[i].cpCost);
        }
        return buf.array();
    }

    public static SShopCfg decodeShop(byte[] data) {
        if (data == null || data.length < SHOP_CFG_SIZE) {
            return null;
        }
        ByteBuffer buf = wrap(data);
        SShopCfg cfg = new SShopCfg();
        cfg.eOT = buf.getInt(SHOP_EOT);
        for (int i = 0; i < cfg.goodCPInfo.length; i++) {
            int base = SHOP_GOOD_CP_INFO + i * 12;
            cfg.goodCPInfo[i].goodsID = buf.getInt(base);
            cfg.goodCPInfo[i].cpType = buf.get(base + 4);
            cfg.goodCPInfo[i].cpCost = buf.getInt(base + 8);
        }
        return cfg;
    }

    // ------------------------------------------------------------- SRobotAICfg

    /** C++ sizeof(SRobotAICfg)：84 字节，无填充 */
    public static final int ROBOT_AI_CFG_SIZE = 84;

    public static byte[] encodeRobotAI(SRobotAICfg cfg) {
        ByteBuffer buf = buffer(ROBOT_AI_CFG_SIZE);
        buf.putInt(0, cfg.aiType);
        buf.putInt(4, cfg.id);
        buf.putInt(8, cfg.modelID);
        buf.putInt(12, cfg.nodeType);
        buf.putInt(16, cfg.parentID);
        putIntArray(buf, 20, cfg.parameters);
        return buf.array();
    }

    public static SRobotAICfg decodeRobotAI(byte[] data) {
        if (data == null || data.length < ROBOT_AI_CFG_SIZE) {
            return null;
        }
        ByteBuffer buf = wrap(data);
        SRobotAICfg cfg = new SRobotAICfg();
        cfg.aiType = buf.getInt(0);
        cfg.id = buf.getInt(4);
        cfg.modelID = buf.getInt(8);
        cfg.nodeType = buf.getInt(12);
        cfg.parentID = buf.getInt(16);
        readIntArray(buf, 20, cfg.parameters);
        return cfg;
    }

    // ---------------------------------------------------------- SRobotAIPathCfg

    /** C++ sizeof(SRobotAIPathCfg)：28 字节 */
    public static final int ROBOT_PATH_CFG_SIZE = 28;

    public static byte[] encodeRobotPath(SRobotAIPathCfg cfg) {
        ByteBuffer buf = buffer(ROBOT_PATH_CFG_SIZE);
        buf.putInt(0, cfg.id);
        buf.putInt(4, cfg.mapID);
        buf.putInt(8, cfg.campID);
        buf.putInt(12, cfg.pathID);
        buf.putFloat(16, cfg.x);
        buf.putFloat(20, cfg.y);
        buf.putFloat(24, cfg.z);
        return buf.array();
    }

    public static SRobotAIPathCfg decodeRobotPath(byte[] data) {
        if (data == null || data.length < ROBOT_PATH_CFG_SIZE) {
            return null;
        }
        ByteBuffer buf = wrap(data);
        SRobotAIPathCfg cfg = new SRobotAIPathCfg();
        cfg.id = buf.getInt(0);
        cfg.mapID = buf.getInt(4);
        cfg.campID = buf.getInt(8);
        cfg.pathID = buf.getInt(12);
        cfg.x = buf.getFloat(16);
        cfg.y = buf.getFloat(20);
        cfg.z = buf.getFloat(24);
        return cfg;
    }

    // ------------------------------------------------------------------ 内部工具

    private static ByteBuffer buffer(int size) {
        ByteBuffer buf = ByteBuffer.allocate(size);
        buf.order(ByteOrder.LITTLE_ENDIAN);
        return buf;
    }

    private static ByteBuffer wrap(byte[] data) {
        ByteBuffer buf = ByteBuffer.wrap(data);
        buf.order(ByteOrder.LITTLE_ENDIAN);
        return buf;
    }

    /** SFightProperty：20 个 int32，共 80 字节 */
    private static void putFightProperty(ByteBuffer buf, int offset, SFightProperty fp) {
        int[] values = {
                fp.phyAttPower, fp.magicAttPower, fp.phyDefAbility, fp.magicDefAbility,
                fp.moveSpeed, fp.attackSpeed, fp.attackDist, fp.maxHP, fp.maxMP,
                fp.hpRecover, fp.mpRecover, fp.reliveSecond, fp.criPersent, fp.criHarm,
                fp.cpRecover, fp.dizzinessCounter, fp.silenceCounter, fp.disarmCounter,
                fp.restrainCounter, fp.invisibleCounter
        };
        for (int i = 0; i < values.length; i++) {
            buf.putInt(offset + i * 4, values[i]);
        }
    }

    private static void readFightProperty(ByteBuffer buf, int offset, SFightProperty fp) {
        fp.phyAttPower = buf.getInt(offset);
        fp.magicAttPower = buf.getInt(offset + 4);
        fp.phyDefAbility = buf.getInt(offset + 8);
        fp.magicDefAbility = buf.getInt(offset + 12);
        fp.moveSpeed = buf.getInt(offset + 16);
        fp.attackSpeed = buf.getInt(offset + 20);
        fp.attackDist = buf.getInt(offset + 24);
        fp.maxHP = buf.getInt(offset + 28);
        fp.maxMP = buf.getInt(offset + 32);
        fp.hpRecover = buf.getInt(offset + 36);
        fp.mpRecover = buf.getInt(offset + 40);
        fp.reliveSecond = buf.getInt(offset + 44);
        fp.criPersent = buf.getInt(offset + 48);
        fp.criHarm = buf.getInt(offset + 52);
        fp.cpRecover = buf.getInt(offset + 56);
        fp.dizzinessCounter = buf.getInt(offset + 60);
        fp.silenceCounter = buf.getInt(offset + 64);
        fp.disarmCounter = buf.getInt(offset + 68);
        fp.restrainCounter = buf.getInt(offset + 72);
        fp.invisibleCounter = buf.getInt(offset + 76);
    }

    private static void putIntArray(ByteBuffer buf, int offset, int[] values) {
        for (int i = 0; i < values.length; i++) {
            buf.putInt(offset + i * 4, values[i]);
        }
    }

    private static void readIntArray(ByteBuffer buf, int offset, int[] target) {
        for (int i = 0; i < target.length; i++) {
            target[i] = buf.getInt(offset + i * 4);
        }
    }

    private static void putVector3(ByteBuffer buf, int offset, float[] pos) {
        buf.putFloat(offset, pos[0]);
        buf.putFloat(offset + 4, pos[1]);
        buf.putFloat(offset + 8, pos[2]);
    }

    private static void readVector3(ByteBuffer buf, int offset, float[] target) {
        target[0] = buf.getFloat(offset);
        target[1] = buf.getFloat(offset + 4);
        target[2] = buf.getFloat(offset + 8);
    }

    private CsCfgCodecs() {
    }
}
