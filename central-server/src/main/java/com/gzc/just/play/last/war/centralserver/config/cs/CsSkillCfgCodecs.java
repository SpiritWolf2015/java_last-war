package com.gzc.just.play.last.war.centralserver.config.cs;

import com.gzc.just.play.last.war.common.config.cs.SEffectInfo;
import com.gzc.just.play.last.war.common.config.cs.SNextSkillEffectCfg;
import com.gzc.just.play.last.war.common.config.cs.SPassiveEffectCfg;
import com.gzc.just.play.last.war.common.config.cs.SPassiveSkillCfg;
import com.gzc.just.play.last.war.common.config.cs.SSNewSkillCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelAccountCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelBaseCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelBufCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelEmitCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelLeadingCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelLinkCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelMoveCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelPurificationCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelRangeCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelSwitchCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModuleSummonCfg;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * 技能类配置的 struct 编解码器（对应 C++ FillStrOfCfg 的内存布局，小端 + 8 字节对齐 padding）。
 *
 * 布局依据 FBAll_Const.h：
 * - SSkillEffectlBaseCfg 公共前缀 1188 字节（skillModelList[16] × 72 字节收尾）
 * - 派生结构在 1188 之后追加各自字段
 * - SEffectInfo 280 字节；SSNextSkillEffectCfg 72 字节
 *
 * padding 一律显式写 0，解析时显式跳过，不依赖其取值。
 */
public final class CsSkillCfgCodecs {

    /** C++ 中 sizeof(SSNewSkillCfg) 的大小 */
    public static final int NEW_SKILL_CFG_SIZE = 1224;
    /** C++ SSkillEffectlBaseCfg 前缀长度 */
    public static final int SKILL_MODEL_BASE_SIZE = 1188;
    public static final int ACCOUNT_CFG_SIZE = 1468;
    public static final int EMIT_CFG_SIZE = 1240;
    public static final int RANGE_CFG_SIZE = 1272;
    public static final int LEADING_CFG_SIZE = 1196;
    public static final int BUF_CFG_SIZE = 4968;
    public static final int SUMMON_CFG_SIZE = 1256;
    public static final int MOVE_CFG_SIZE = 1224;
    public static final int SWITCH_CFG_SIZE = 1264;
    public static final int PURIFICATION_CFG_SIZE = 1272;
    public static final int LINK_CFG_SIZE = 3524;
    public static final int PASSIVE_SKILL_CFG_SIZE = 3832;
    /** bloodseek / rebound */
    public static final int PASSIVE_EFFECT_CFG_SIZE = 20;
    /** relive */
    public static final int PASSIVE_RELIVE_CFG_SIZE = 24;

    // ------------------------------------------------------------ 公共前缀

    private static final int BASE_MODEL_ID = 0;
    private static final int BASE_MODEL_TYPE = 4;
    private static final int BASE_IS_COOL_DOWN = 8;
    private static final int BASE_TRIGGER_RATE = 12;
    private static final int BASE_AFFECT_BUILDING = 16;
    private static final int BASE_AFFECT_HERO = 17;
    private static final int BASE_AFFECT_MONSTER = 18;
    private static final int BASE_TARGET_TYPE = 24;
    private static final int BASE_BUFF_TARGET = 28;
    private static final int BASE_RELEASE_DELAY = 32;
    private static final int BASE_MODEL_LIST = 36;

    private static void putBase(ByteBuffer buf, SSkillModelBaseCfg cfg) {
        buf.putInt(BASE_MODEL_ID, cfg.skillModelID);
        buf.putInt(BASE_MODEL_TYPE, cfg.skillModelType);
        buf.put(BASE_IS_COOL_DOWN, (byte) (cfg.isCoolDown ? 1 : 0));
        buf.putInt(BASE_TRIGGER_RATE, cfg.triggerRate);
        buf.put(BASE_AFFECT_BUILDING, (byte) (cfg.ifAffectBuilding ? 1 : 0));
        buf.put(BASE_AFFECT_HERO, (byte) (cfg.ifAffectHero ? 1 : 0));
        buf.put(BASE_AFFECT_MONSTER, (byte) (cfg.ifAffectMonster ? 1 : 0));
        buf.putInt(BASE_TARGET_TYPE, cfg.targetType);
        buf.putInt(BASE_BUFF_TARGET, cfg.buffTarget);
        buf.putInt(BASE_RELEASE_DELAY, cfg.releaseTimeDelay);
        putNextSkillEffectList(buf, BASE_MODEL_LIST, cfg.skillModelList);
    }

    private static void readBase(ByteBuffer buf, SSkillModelBaseCfg cfg) {
        cfg.skillModelID = buf.getInt(BASE_MODEL_ID);
        cfg.skillModelType = buf.getInt(BASE_MODEL_TYPE);
        cfg.isCoolDown = buf.get(BASE_IS_COOL_DOWN) != 0;
        cfg.triggerRate = buf.getInt(BASE_TRIGGER_RATE);
        cfg.ifAffectBuilding = buf.get(BASE_AFFECT_BUILDING) != 0;
        cfg.ifAffectHero = buf.get(BASE_AFFECT_HERO) != 0;
        cfg.ifAffectMonster = buf.get(BASE_AFFECT_MONSTER) != 0;
        cfg.targetType = buf.getInt(BASE_TARGET_TYPE);
        cfg.buffTarget = buf.getInt(BASE_BUFF_TARGET);
        cfg.releaseTimeDelay = buf.getInt(BASE_RELEASE_DELAY);
        readNextSkillEffectList(buf, BASE_MODEL_LIST, cfg.skillModelList);
    }

    /** SSNextSkillEffectCfg：effectID(4) + delay(4) + dependedArr[16](64) = 72 字节 */
    private static void putNextSkillEffectList(ByteBuffer buf, int offset, SNextSkillEffectCfg[] list) {
        for (int i = 0; i < list.length; i++) {
            int base = offset + i * 72;
            buf.putInt(base, list[i].skillEffectID);
            buf.putInt(base + 4, list[i].delay);
            for (int d = 0; d < list[i].dependedArr.length; d++) {
                buf.putInt(base + 8 + d * 4, list[i].dependedArr[d]);
            }
        }
    }

    private static void readNextSkillEffectList(ByteBuffer buf, int offset, SNextSkillEffectCfg[] list) {
        for (int i = 0; i < list.length; i++) {
            int base = offset + i * 72;
            list[i].skillEffectID = buf.getInt(base);
            list[i].delay = buf.getInt(base + 4);
            for (int d = 0; d < list[i].dependedArr.length; d++) {
                list[i].dependedArr[d] = buf.getInt(base + 8 + d * 4);
            }
        }
    }

    /** SEffectInfo 280 字节（C++ sizeof：12 + 16*4*4 + 1(+pad) + 4 + 4，尾部按 4 字节对齐） */
    private static void putEffectInfo(ByteBuffer buf, int offset, SEffectInfo e) {
        buf.putInt(offset, e.effectCate);
        buf.putInt(offset + 4, e.effectBaseValue);
        buf.putInt(offset + 8, e.effectRate);
        int base = offset + 12;
        for (int i = 0; i < 16; i++) {
            buf.putInt(base + i * 4, e.addCacuCate[i]);
        }
        base = offset + 12 + 64;
        for (int i = 0; i < 16; i++) {
            buf.putInt(base + i * 4, e.addCacuValue[i]);
        }
        base = offset + 12 + 128;
        for (int i = 0; i < 16; i++) {
            buf.putInt(base + i * 4, e.multCacuCate[i]);
        }
        base = offset + 12 + 192;
        for (int i = 0; i < 16; i++) {
            buf.putInt(base + i * 4, e.multCacuValue[i]);
        }
        int tail = offset + 12 + 256;
        buf.put(tail, (byte) (e.ifBlastAttack ? 1 : 0));
        buf.putInt(tail + 4, e.blastAttPercent);
        buf.putInt(tail + 8, e.blastAttRate);
    }

    private static void readEffectInfo(ByteBuffer buf, int offset, SEffectInfo e) {
        e.effectCate = buf.getInt(offset);
        e.effectBaseValue = buf.getInt(offset + 4);
        e.effectRate = buf.getInt(offset + 8);
        int base = offset + 12;
        for (int i = 0; i < 16; i++) {
            e.addCacuCate[i] = buf.getInt(base + i * 4);
        }
        base = offset + 76;
        for (int i = 0; i < 16; i++) {
            e.addCacuValue[i] = buf.getInt(base + i * 4);
        }
        base = offset + 140;
        for (int i = 0; i < 16; i++) {
            e.multCacuCate[i] = buf.getInt(base + i * 4);
        }
        base = offset + 204;
        for (int i = 0; i < 16; i++) {
            e.multCacuValue[i] = buf.getInt(base + i * 4);
        }
        int tail = offset + 268;
        e.ifBlastAttack = buf.get(tail) != 0;
        e.blastAttPercent = buf.getInt(tail + 4);
        e.blastAttRate = buf.getInt(tail + 8);
    }

    // ------------------------------------------------------------ SSNewSkillCfg

    public static byte[] encodeNewSkill(SSNewSkillCfg c) {
        ByteBuffer buf = buffer(NEW_SKILL_CFG_SIZE);
        buf.putInt(0, c.skillID);
        buf.putInt(4, c.skillType);
        // 偏移对齐 C++ SSNewSkillCfg（FBAll_Const.h:2392-2416，sizeof=1224）：
        // 0 skillID / 4 skillType / 8 bIfNomalAttack(1B) / 9 bIsConsumeSkill(1B) / 10 pad(2)
        // 12 eReleaseWay / 16 n32UpgradeLevel / 20..44 各 INT32 / 48 fReleaseDist / 52 eUseWay
        // 56 n32TriggerRate / 60..63 四个 BOOLEAN / 64 bIfImpact / 65 pad(3) / 68 eSkillTargetCate
        // 72 asSkillModelList[16]（1152）
        buf.put(8, (byte) (c.ifNomalAttack ? 1 : 0));
        buf.put(9, (byte) (c.isConsumeSkill ? 1 : 0));
        buf.putInt(12, c.releaseWay);
        buf.putInt(16, c.upgradeLevel);
        buf.putInt(20, c.useMP);
        buf.putInt(24, c.useHP);
        buf.putInt(28, c.useCP);
        buf.putInt(32, c.prepareMilsec);
        buf.putInt(36, c.coolDown);
        buf.putInt(40, c.releaseMilsec);
        buf.putInt(44, c.skillLastTime);
        buf.putFloat(48, c.releaseDist);
        buf.putInt(52, c.useWay);
        buf.putInt(56, c.triggerRate);
        buf.put(60, (byte) (c.ifAffectBuilding ? 1 : 0));
        buf.put(61, (byte) (c.ifAffectHero ? 1 : 0));
        buf.put(62, (byte) (c.ifAffectMonster ? 1 : 0));
        buf.put(63, (byte) (c.ifCheckTarState ? 1 : 0));
        buf.put(64, (byte) (c.ifImpact ? 1 : 0));
        buf.putInt(68, c.skillTargetCate);
        putNextSkillEffectList(buf, 72, c.skillModelList);
        return buf.array();
    }

    public static SSNewSkillCfg decodeNewSkill(byte[] data) {
        if (data == null || data.length < NEW_SKILL_CFG_SIZE) {
            return null;
        }
        ByteBuffer buf = wrap(data);
        SSNewSkillCfg c = new SSNewSkillCfg();
        c.skillID = buf.getInt(0);
        c.skillType = buf.getInt(4);
        c.ifNomalAttack = buf.get(8) != 0;
        c.isConsumeSkill = buf.get(9) != 0;
        c.releaseWay = buf.getInt(12);
        c.upgradeLevel = buf.getInt(16);
        c.useMP = buf.getInt(20);
        c.useHP = buf.getInt(24);
        c.useCP = buf.getInt(28);
        c.prepareMilsec = buf.getInt(32);
        c.coolDown = buf.getInt(36);
        c.releaseMilsec = buf.getInt(40);
        c.skillLastTime = buf.getInt(44);
        c.releaseDist = buf.getFloat(48);
        c.useWay = buf.getInt(52);
        c.triggerRate = buf.getInt(56);
        c.ifAffectBuilding = buf.get(60) != 0;
        c.ifAffectHero = buf.get(61) != 0;
        c.ifAffectMonster = buf.get(62) != 0;
        c.ifCheckTarState = buf.get(63) != 0;
        c.ifImpact = buf.get(64) != 0;
        c.skillTargetCate = buf.getInt(68);
        readNextSkillEffectList(buf, 72, c.skillModelList);
        return c;
    }

    // --------------------------------------------------- SkillModel 派生结构

    public static byte[] encodeAccount(SSkillModelAccountCfg c) {
        ByteBuffer buf = buffer(ACCOUNT_CFG_SIZE);
        putBase(buf, c);
        putEffectInfo(buf, SKILL_MODEL_BASE_SIZE, c.effectInfo);
        return buf.array();
    }

    public static SSkillModelAccountCfg decodeAccount(byte[] data) {
        if (data == null || data.length < ACCOUNT_CFG_SIZE) {
            return null;
        }
        ByteBuffer buf = wrap(data);
        SSkillModelAccountCfg c = new SSkillModelAccountCfg();
        readBase(buf, c);
        readEffectInfo(buf, SKILL_MODEL_BASE_SIZE, c.effectInfo);
        return c;
    }

    public static byte[] encodeEmit(SSkillModelEmitCfg c) {
        ByteBuffer buf = buffer(EMIT_CFG_SIZE);
        putBase(buf, c);
        buf.putInt(1188, c.useMP);
        buf.putInt(1192, c.useHP);
        buf.putInt(1196, c.useCP);
        buf.putInt(1200, c.emitType);
        buf.putInt(1204, c.projFlySpeed);
        buf.putInt(1208, c.flyPar1);
        buf.putInt(1212, c.flyPar2);
        buf.putInt(1216, c.flyPar3);
        buf.put(1220, (byte) (c.isPenetrate ? 1 : 0));
        buf.putInt(1224, c.projectileLifeTime);
        buf.putInt(1228, c.projectileCollideRadius);
        buf.putInt(1232, c.projectileNum);
        buf.putInt(1236, c.projectileAngle);
        return buf.array();
    }

    public static SSkillModelEmitCfg decodeEmit(byte[] data) {
        if (data == null || data.length < EMIT_CFG_SIZE) {
            return null;
        }
        ByteBuffer buf = wrap(data);
        SSkillModelEmitCfg c = new SSkillModelEmitCfg();
        readBase(buf, c);
        c.useMP = buf.getInt(1188);
        c.useHP = buf.getInt(1192);
        c.useCP = buf.getInt(1196);
        c.emitType = buf.getInt(1200);
        c.projFlySpeed = buf.getInt(1204);
        c.flyPar1 = buf.getInt(1208);
        c.flyPar2 = buf.getInt(1212);
        c.flyPar3 = buf.getInt(1216);
        c.isPenetrate = buf.get(1220) != 0;
        c.projectileLifeTime = buf.getInt(1224);
        c.projectileCollideRadius = buf.getInt(1228);
        c.projectileNum = buf.getInt(1232);
        c.projectileAngle = buf.getInt(1236);
        return c;
    }

    public static byte[] encodeRange(SSkillModelRangeCfg c) {
        ByteBuffer buf = buffer(RANGE_CFG_SIZE);
        putBase(buf, c);
        buf.putInt(1188, c.useMp);
        buf.putInt(1192, c.useHp);
        buf.putInt(1196, c.useCP);
        buf.putInt(1200, c.skillAOECate);
        buf.putInt(1204, c.rangeInterval);
        buf.putInt(1208, c.rangeTimes);
        buf.putInt(1212, c.skillShapeType);
        buf.putInt(1216, c.rangePar1);
        buf.putInt(1220, c.rangePar2);
        buf.putInt(1224, c.maxEffectObj);
        buf.putInt(1228, c.lifeTime);
        putByteArray(buf, 1232, c.attackEffect, 32);
        buf.putInt(1264, c.releaseDist);
        buf.put(1268, (byte) (c.ifHasEffect ? 1 : 0));
        return buf.array();
    }

    public static SSkillModelRangeCfg decodeRange(byte[] data) {
        if (data == null || data.length < RANGE_CFG_SIZE) {
            return null;
        }
        ByteBuffer buf = wrap(data);
        SSkillModelRangeCfg c = new SSkillModelRangeCfg();
        readBase(buf, c);
        c.useMp = buf.getInt(1188);
        c.useHp = buf.getInt(1192);
        c.useCP = buf.getInt(1196);
        c.skillAOECate = buf.getInt(1200);
        c.rangeInterval = buf.getInt(1204);
        c.rangeTimes = buf.getInt(1208);
        c.skillShapeType = buf.getInt(1212);
        c.rangePar1 = buf.getInt(1216);
        c.rangePar2 = buf.getInt(1220);
        c.maxEffectObj = buf.getInt(1224);
        c.lifeTime = buf.getInt(1228);
        c.attackEffect = readByteArray(buf, 1232, 32);
        c.releaseDist = buf.getInt(1264);
        c.ifHasEffect = buf.get(1268) != 0;
        return c;
    }

    public static byte[] encodeLeading(SSkillModelLeadingCfg c) {
        ByteBuffer buf = buffer(LEADING_CFG_SIZE);
        putBase(buf, c);
        buf.putInt(1188, c.leadingTime);
        buf.put(1192, (byte) (c.isCheckTargetSta ? 1 : 0));
        return buf.array();
    }

    public static SSkillModelLeadingCfg decodeLeading(byte[] data) {
        if (data == null || data.length < LEADING_CFG_SIZE) {
            return null;
        }
        ByteBuffer buf = wrap(data);
        SSkillModelLeadingCfg c = new SSkillModelLeadingCfg();
        readBase(buf, c);
        c.leadingTime = buf.getInt(1188);
        c.isCheckTargetSta = buf.get(1192) != 0;
        return c;
    }

    public static byte[] encodeBuf(SSkillModelBufCfg c) {
        ByteBuffer buf = buffer(BUF_CFG_SIZE);
        putBase(buf, c);
        buf.putInt(1188, c.useMp);
        buf.putInt(1192, c.useHp);
        buf.putInt(1196, c.useCP);
        buf.putInt(1200, c.buffType);
        buf.putInt(1204, c.effectLastTick);
        buf.putInt(1208, c.effectInterval);
        buf.putInt(1212, c.replaceType);
        buf.putInt(1216, c.replaceTimes);
        buf.putInt(1220, c.rejectId);
        buf.putInt(1224, c.replaceId);
        // 对齐 C++ SSkillModelBufCfg（FBAll_Const.h:2428，sizeof=4968）：
        // 1188 useMp / 1192 useHp / 1196 useCP / 1200 eBuffType / 1204 lastTick / 1208 interval
        // 1212 eReplaceType / 1216 replaceTimes / 1220 rejectId / 1224 replaceId
        // 1228 bIfClearAtDie(1B) / 1229 n32FlyEffectID(BOOLEAN，C++ 声明为 BOOLEAN 不是 INT32)
        // 1232 asSkillStartModelList[16] / 2384 asSkillIntervalModelList[16]
        // 3536 asSkillEndModelList[16] / 4688 sEffectInfo(280)
        buf.put(1228, (byte) (c.ifClearAtDie ? 1 : 0));
        buf.put(1229, (byte) (c.flyEffectID != 0 ? 1 : 0));
        putNextSkillEffectList(buf, 1232, c.startModelList);
        putNextSkillEffectList(buf, 2384, c.intervalModelList);
        putNextSkillEffectList(buf, 3536, c.endModelList);
        putEffectInfo(buf, 4688, c.effectInfo);
        return buf.array();
    }

    public static SSkillModelBufCfg decodeBuf(byte[] data) {
        if (data == null || data.length < BUF_CFG_SIZE) {
            return null;
        }
        ByteBuffer buf = wrap(data);
        SSkillModelBufCfg c = new SSkillModelBufCfg();
        readBase(buf, c);
        c.useMp = buf.getInt(1188);
        c.useHp = buf.getInt(1192);
        c.useCP = buf.getInt(1196);
        c.buffType = buf.getInt(1200);
        c.effectLastTick = buf.getInt(1204);
        c.effectInterval = buf.getInt(1208);
        c.replaceType = buf.getInt(1212);
        c.replaceTimes = buf.getInt(1216);
        c.rejectId = buf.getInt(1220);
        c.replaceId = buf.getInt(1224);
        c.ifClearAtDie = buf.get(1228) != 0;
        c.flyEffectID = buf.get(1229) != 0 ? 1 : 0;
        readNextSkillEffectList(buf, 1232, c.startModelList);
        readNextSkillEffectList(buf, 2384, c.intervalModelList);
        readNextSkillEffectList(buf, 3536, c.endModelList);
        readEffectInfo(buf, 4688, c.effectInfo);
        return c;
    }

    public static byte[] encodeSummon(SSkillModuleSummonCfg c) {
        ByteBuffer buf = buffer(SUMMON_CFG_SIZE);
        putBase(buf, c);
        buf.putInt(1188, c.useMp);
        buf.putInt(1192, c.useHp);
        buf.putInt(1196, c.useCP);
        buf.putInt(1200, c.summonType);
        buf.putInt(1204, c.summonWayType);
        putIntArray(buf, 1208, c.npcId);
        putIntArray(buf, 1228, c.summonNum);
        buf.putInt(1248, c.distance);
        buf.putInt(1252, c.lifeTime);
        return buf.array();
    }

    public static SSkillModuleSummonCfg decodeSummon(byte[] data) {
        if (data == null || data.length < SUMMON_CFG_SIZE) {
            return null;
        }
        ByteBuffer buf = wrap(data);
        SSkillModuleSummonCfg c = new SSkillModuleSummonCfg();
        readBase(buf, c);
        c.useMp = buf.getInt(1188);
        c.useHp = buf.getInt(1192);
        c.useCP = buf.getInt(1196);
        c.summonType = buf.getInt(1200);
        c.summonWayType = buf.getInt(1204);
        readIntArray(buf, 1208, c.npcId);
        readIntArray(buf, 1228, c.summonNum);
        c.distance = buf.getInt(1248);
        c.lifeTime = buf.getInt(1252);
        return c;
    }

    public static byte[] encodeMove(SSkillModelMoveCfg c) {
        ByteBuffer buf = buffer(MOVE_CFG_SIZE);
        putBase(buf, c);
        buf.putInt(1188, c.useMP);
        buf.putInt(1192, c.useHP);
        buf.putInt(1196, c.useCP);
        buf.putInt(1200, c.moveType);
        buf.putInt(1204, c.movedTargetType);
        buf.putInt(1208, c.moveToTargetType);
        buf.putInt(1212, c.angle);
        buf.putInt(1216, c.distance);
        buf.putInt(1220, c.speed);
        return buf.array();
    }

    public static SSkillModelMoveCfg decodeMove(byte[] data) {
        if (data == null || data.length < MOVE_CFG_SIZE) {
            return null;
        }
        ByteBuffer buf = wrap(data);
        SSkillModelMoveCfg c = new SSkillModelMoveCfg();
        readBase(buf, c);
        c.useMP = buf.getInt(1188);
        c.useHP = buf.getInt(1192);
        c.useCP = buf.getInt(1196);
        c.moveType = buf.getInt(1200);
        c.movedTargetType = buf.getInt(1204);
        c.moveToTargetType = buf.getInt(1208);
        c.angle = buf.getInt(1212);
        c.distance = buf.getInt(1216);
        c.speed = buf.getInt(1220);
        return c;
    }

    public static byte[] encodeSwitch(SSkillModelSwitchCfg c) {
        ByteBuffer buf = buffer(SWITCH_CFG_SIZE);
        putBase(buf, c);
        buf.putInt(1188, c.useMP);
        buf.putInt(1192, c.useHP);
        buf.putInt(1196, c.useCP);
        putIntArray(buf, 1200, c.passitiveEffectList);
        return buf.array();
    }

    public static SSkillModelSwitchCfg decodeSwitch(byte[] data) {
        if (data == null || data.length < SWITCH_CFG_SIZE) {
            return null;
        }
        ByteBuffer buf = wrap(data);
        SSkillModelSwitchCfg c = new SSkillModelSwitchCfg();
        readBase(buf, c);
        c.useMP = buf.getInt(1188);
        c.useHP = buf.getInt(1192);
        c.useCP = buf.getInt(1196);
        readIntArray(buf, 1200, c.passitiveEffectList);
        return c;
    }

    public static byte[] encodePurification(SSkillModelPurificationCfg c) {
        ByteBuffer buf = buffer(PURIFICATION_CFG_SIZE);
        putBase(buf, c);
        buf.putInt(1188, c.useMP);
        buf.putInt(1192, c.useHP);
        buf.putInt(1196, c.useCP);
        buf.putInt(1200, c.purType);
        putIntArray(buf, 1204, c.purParameters);
        buf.putInt(1268, c.maxNum);
        return buf.array();
    }

    public static SSkillModelPurificationCfg decodePurification(byte[] data) {
        if (data == null || data.length < PURIFICATION_CFG_SIZE) {
            return null;
        }
        ByteBuffer buf = wrap(data);
        SSkillModelPurificationCfg c = new SSkillModelPurificationCfg();
        readBase(buf, c);
        c.useMP = buf.getInt(1188);
        c.useHP = buf.getInt(1192);
        c.useCP = buf.getInt(1196);
        c.purType = buf.getInt(1200);
        readIntArray(buf, 1204, c.purParameters);
        c.maxNum = buf.getInt(1268);
        return c;
    }

    public static byte[] encodeLink(SSkillModelLinkCfg c) {
        ByteBuffer buf = buffer(LINK_CFG_SIZE);
        putBase(buf, c);
        buf.putInt(1188, c.useMP);
        buf.putInt(1192, c.useHP);
        buf.putInt(1196, c.useCP);
        buf.put(1200, (byte) (c.ifCanBeBreak ? 1 : 0));
        buf.putInt(1204, c.startPointType);
        buf.put(1208, (byte) (c.ifMoveBreak ? 1 : 0));
        buf.putInt(1212, c.farthestDistance);
        buf.putInt(1216, c.lastTime);
        putNextSkillEffectList(buf, 1220, c.breakModelList);
        putNextSkillEffectList(buf, 2372, c.finishModelList);
        return buf.array();
    }

    public static SSkillModelLinkCfg decodeLink(byte[] data) {
        if (data == null || data.length < LINK_CFG_SIZE) {
            return null;
        }
        ByteBuffer buf = wrap(data);
        SSkillModelLinkCfg c = new SSkillModelLinkCfg();
        readBase(buf, c);
        c.useMP = buf.getInt(1188);
        c.useHP = buf.getInt(1192);
        c.useCP = buf.getInt(1196);
        c.ifCanBeBreak = buf.get(1200) != 0;
        c.startPointType = buf.getInt(1204);
        c.ifMoveBreak = buf.get(1208) != 0;
        c.farthestDistance = buf.getInt(1212);
        c.lastTime = buf.getInt(1216);
        readNextSkillEffectList(buf, 1220, c.breakModelList);
        readNextSkillEffectList(buf, 2372, c.finishModelList);
        return c;
    }

    // --------------------------------------------------------- 被动技能与效果

    public static byte[] encodePassiveSkill(SPassiveSkillCfg c) {
        ByteBuffer buf = buffer(PASSIVE_SKILL_CFG_SIZE);
        buf.putInt(0, c.passiveSkillID);
        buf.putInt(4, c.releaseWay);
        buf.putInt(8, c.upgradeLevel);
        buf.putInt(12, c.useMP);
        buf.putInt(16, c.useHP);
        buf.putInt(20, c.useCP);
        buf.putInt(24, c.cooldown);
        putIntArray(buf, 32, c.triggerType);
        buf.putInt(288, c.triggerRate);
        buf.putInt(292, c.triggerInterval);
        buf.put(296, (byte) (c.ifAffectBuilding ? 1 : 0));
        buf.put(297, (byte) (c.ifAffectHero ? 1 : 0));
        buf.put(298, (byte) (c.ifAffectMonster ? 1 : 0));
        buf.putInt(300, c.passiveSkillTargetType);
        buf.put(304, (byte) (c.ifEffectOnDis ? 1 : 0));
        putNextSkillEffectList(buf, 308, c.startSkillModelList);
        putNextSkillEffectList(buf, 1460, c.endSkillModelList);
        putNextSkillEffectList(buf, 2612, c.skillModelList);
        putIntArray(buf, 3764, c.passitiveEffectList);
        buf.put(3828, (byte) (c.ifHasStartEffect ? 1 : 0));
        buf.put(3829, (byte) (c.ifHasReleaseEffect ? 1 : 0));
        buf.put(3830, (byte) (c.ifSendColdDown ? 1 : 0));
        return buf.array();
    }

    public static SPassiveSkillCfg decodePassiveSkill(byte[] data) {
        if (data == null || data.length < PASSIVE_SKILL_CFG_SIZE) {
            return null;
        }
        ByteBuffer buf = wrap(data);
        SPassiveSkillCfg c = new SPassiveSkillCfg();
        c.passiveSkillID = buf.getInt(0);
        c.releaseWay = buf.getInt(4);
        c.upgradeLevel = buf.getInt(8);
        c.useMP = buf.getInt(12);
        c.useHP = buf.getInt(16);
        c.useCP = buf.getInt(20);
        c.cooldown = buf.getInt(24);
        readIntArray(buf, 32, c.triggerType);
        c.triggerRate = buf.getInt(288);
        c.triggerInterval = buf.getInt(292);
        c.ifAffectBuilding = buf.get(296) != 0;
        c.ifAffectHero = buf.get(297) != 0;
        c.ifAffectMonster = buf.get(298) != 0;
        c.passiveSkillTargetType = buf.getInt(300);
        c.ifEffectOnDis = buf.get(304) != 0;
        readNextSkillEffectList(buf, 308, c.startSkillModelList);
        readNextSkillEffectList(buf, 1460, c.endSkillModelList);
        readNextSkillEffectList(buf, 2612, c.skillModelList);
        readIntArray(buf, 3764, c.passitiveEffectList);
        c.ifHasStartEffect = buf.get(3828) != 0;
        c.ifHasReleaseEffect = buf.get(3829) != 0;
        c.ifSendColdDown = buf.get(3830) != 0;
        return c;
    }

    /** bloodseek / rebound（20 字节） */
    public static byte[] encodePassiveEffect(SPassiveEffectCfg c) {
        ByteBuffer buf = buffer(PASSIVE_EFFECT_CFG_SIZE);
        buf.putInt(0, c.passitiveEffectID);
        buf.putInt(4, c.baseValue);
        buf.putInt(8, c.percent);
        buf.putInt(12, c.targetHealthPercent);
        buf.putInt(16, c.selfHealthPercent);
        return buf.array();
    }

    public static SPassiveEffectCfg decodePassiveEffect(byte[] data) {
        if (data == null || data.length < PASSIVE_EFFECT_CFG_SIZE) {
            return null;
        }
        ByteBuffer buf = wrap(data);
        SPassiveEffectCfg c = new SPassiveEffectCfg();
        c.passitiveEffectID = buf.getInt(0);
        c.baseValue = buf.getInt(4);
        c.percent = buf.getInt(8);
        c.targetHealthPercent = buf.getInt(12);
        c.selfHealthPercent = buf.getInt(16);
        return c;
    }

    /** relive（24 字节） */
    public static byte[] encodePassiveRelive(SPassiveEffectCfg c) {
        ByteBuffer buf = buffer(PASSIVE_RELIVE_CFG_SIZE);
        buf.putInt(0, c.passitiveEffectID);
        buf.putInt(4, c.waitMilSec);
        buf.putInt(8, c.baseHP);
        buf.putInt(12, c.percentHP);
        buf.putInt(16, c.baseMP);
        buf.putInt(20, c.percentMP);
        return buf.array();
    }

    public static SPassiveEffectCfg decodePassiveRelive(byte[] data) {
        if (data == null || data.length < PASSIVE_RELIVE_CFG_SIZE) {
            return null;
        }
        ByteBuffer buf = wrap(data);
        SPassiveEffectCfg c = new SPassiveEffectCfg();
        c.passitiveEffectID = buf.getInt(0);
        c.waitMilSec = buf.getInt(4);
        c.baseHP = buf.getInt(8);
        c.percentHP = buf.getInt(12);
        c.baseMP = buf.getInt(16);
        c.percentMP = buf.getInt(20);
        return c;
    }

    // ------------------------------------------------------------------ 工具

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

    /** char[] 字段：按 ISO-8859-1 逐字节写入，剩余位补 0 */
    private static void putByteArray(ByteBuffer buf, int offset, String text, int capacity) {
        byte[] bytes = text == null ? new byte[0] : text.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);
        for (int i = 0; i < capacity; i++) {
            buf.put(offset + i, (byte) (i < Math.min(bytes.length, capacity - 1) ? bytes[i] : 0));
        }
    }

    private static String readByteArray(ByteBuffer buf, int offset, int capacity) {
        byte[] bytes = new byte[capacity];
        for (int i = 0; i < capacity; i++) {
            bytes[i] = buf.get(offset + i);
        }
        int end = bytes.length;
        while (end > 0 && bytes[end - 1] == 0) {
            end--;
        }
        return new String(bytes, 0, end, java.nio.charset.StandardCharsets.ISO_8859_1);
    }

    private CsSkillCfgCodecs() {
    }
}
