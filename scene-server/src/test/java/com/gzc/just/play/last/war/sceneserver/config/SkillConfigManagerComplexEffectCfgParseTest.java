package com.gzc.just.play.last.war.sceneserver.config;

import com.gzc.just.play.last.war.sceneserver.skill.SkillType;
import com.google.protobuf.ByteString;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("SkillConfigManager 复杂效果配置解析测试")
class SkillConfigManagerComplexEffectCfgParseTest {

    /** 该用例只验证解析方法本身，进程级单例在容器场景由 Spring 注入；这里显式 new 一份专供本用例。 */
    private static final SkillConfigManager mgr = new SkillConfigManager();

    @Test
    @DisplayName("parseSkillModelEmitCfg：应解析 AUTO_FIND 与投射物关键字段")
    void parseSkillModelEmitCfgShouldMapAutoFindFields() throws Exception {
        int emitCfgBytes = getIntConstant("C_EMIT_CFG_BYTES");
        int baseCfgBytes = getIntConstant("C_BASE_CFG_BYTES");
        int baseFixedBytes = getIntConstant("C_BASE_FIXED_BYTES");

        ByteBuffer buf = ByteBuffer.allocate(emitCfgBytes).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(0, 92001);
        buf.put(8, (byte) 1);     // cooldownEnabled

        buf.putInt(12, 500);      // triggerRatePermille
        buf.put(16, (byte) 0);    // affectBuilding
        buf.put(17, (byte) 1);    // affectHero
        buf.put(18, (byte) 0);    // affectMonster
        buf.putInt(24, 1);        // targetTypeCode -> ALLY
        buf.putInt(32, 120);      // releaseDelay


        buf.putInt(baseFixedBytes, 99001);          // hit next effect id
        buf.putInt(baseFixedBytes + 4, 250);        // hit next delay
        buf.putInt(baseFixedBytes + 8, 88001);      // dependedArr[0]

        int emitBase = baseCfgBytes;
        buf.putInt(emitBase + 12, 7);   // AUTO_FIND
        buf.putInt(emitBase + 16, 345); // projectileSpeed
        buf.putInt(emitBase + 20, 3);   // flyPar1 -> bounceMaxCount
        buf.putInt(emitBase + 24, 456); // flyPar2 -> bounceSearchRange
        buf.putInt(emitBase + 28, 2);   // flyPar3
        buf.put(emitBase + 32, (byte) 1); // penetrate
        buf.putInt(emitBase + 36, 789); // projectileLifeTime
        buf.putInt(emitBase + 40, 12);  // collideRadius
        buf.putInt(emitBase + 44, 4);   // projectileNum
        buf.putInt(emitBase + 48, 15);  // projectileAngle

        EffectConfig cfg = invokeParse("parseSkillModelEmitCfg", ByteString.copyFrom(buf.array()));
        assertNotNull(cfg);
        assertEquals(92001, cfg.getEffectId());
        assertEquals(EffectConfig.EffectType.FLY, cfg.getEffectType());
        assertEquals(EffectConfig.FlyEmitType.AUTO_FIND, cfg.getFlyEmitType());
        assertEquals(345.0f, cfg.getProjectileSpeed());
        assertEquals(3, cfg.getBounceMaxCount());
        assertEquals(456.0f, cfg.getBounceSearchRange());
        assertEquals(2, cfg.getFlyPar3());
        assertTrue(cfg.isProjectilePenetrate());
        assertEquals(789, cfg.getDuration());
        assertEquals(12.0f, cfg.getProjectileCollideRadius());
        assertEquals(4, cfg.getProjectileNum());
        assertEquals(15, cfg.getProjectileAngleDeg());
        assertEquals(120, cfg.getTriggerDelay());
        assertEquals(0.5f, cfg.getTriggerChance());
        assertFalse(cfg.isAffectBuilding());
        assertTrue(cfg.isAffectHero());
        assertFalse(cfg.isAffectMonster());
        assertEquals(EffectConfig.TargetType.ALLY, cfg.getTargetType());
        assertEquals(99001, cfg.getHitNextEffectIds().get(0));

        assertEquals(250, cfg.getHitNextEffects().get(0).getDelayMs());
        assertEquals(88001, cfg.getHitNextEffects().get(0).getDependedArr().get(0));
    }

    @Test
    @DisplayName("parseSkillModelRangeCfg：应解析范围形状、次数、前摇与表现标志")
    void parseSkillModelRangeCfgShouldMapCoreFields() throws Exception {
        int rangeCfgBytes = getIntConstant("C_RANGE_CFG_BYTES");
        int baseCfgBytes = getIntConstant("C_BASE_CFG_BYTES");
        int baseFixedBytes = getIntConstant("C_BASE_FIXED_BYTES");

        ByteBuffer buf = ByteBuffer.allocate(rangeCfgBytes).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(0, 92002);
        buf.putInt(12, 1000);
        buf.putInt(32, 300);

        buf.putInt(baseFixedBytes, 99002);
        buf.putInt(baseFixedBytes + 4, 0);

        int rangeBase = baseCfgBytes;
        buf.putInt(rangeBase + 12, 3);   // FIX_DIST_EX
        buf.putInt(rangeBase + 16, 800); // interval
        buf.putInt(rangeBase + 20, 2);   // rangeTimes
        buf.putInt(rangeBase + 24, 3);   // SECTOR
        buf.putInt(rangeBase + 28, 120); // rangePar1
        buf.putInt(rangeBase + 32, 90);  // rangePar2
        buf.putInt(rangeBase + 36, 5);   // maxTargets
        buf.putInt(rangeBase + 40, 5000);// lifeTime
        buf.putInt(rangeBase + 76, 250); // releaseDist
        buf.put(rangeBase + 80, (byte) 1); // rangeHasEffect

        EffectConfig cfg = invokeParse("parseSkillModelRangeCfg", ByteString.copyFrom(buf.array()));
        assertNotNull(cfg);
        assertEquals(92002, cfg.getEffectId());
        assertEquals(EffectConfig.EffectType.RANGE, cfg.getEffectType());
        assertEquals(EffectConfig.SkillAOECate.FIX_DIST_EX, cfg.getSkillAoeCate());
        assertEquals(EffectConfig.RangeShapeType.SECTOR, cfg.getRangeShapeType());
        assertEquals(800, cfg.getIntervalTime());
        assertEquals(2, cfg.getRangeTimes());
        assertEquals(120.0f, cfg.getRangePar1());
        assertEquals(90.0f, cfg.getRangePar2());
        assertEquals(5, cfg.getMaxTargets());
        assertEquals(5000, cfg.getDuration());
        assertEquals(250.0f, cfg.getReleaseDist());
        assertTrue(cfg.isRangeHasEffect());
        assertEquals(300, cfg.getTriggerDelay());
        assertEquals(99002, cfg.getIntervalNextEffectIds().get(0));
    }

    @Test
    @DisplayName("parseSkillModelLeadingCfg：应解析引导时长、目标检查与打断/移动标志")
    void parseSkillModelLeadingCfgShouldMapCoreFields() throws Exception {
        int leadingCfgBytes = getIntConstant("C_LEADING_CFG_BYTES");
        int baseCfgBytes = getIntConstant("C_BASE_CFG_BYTES");
        int baseFixedBytes = getIntConstant("C_BASE_FIXED_BYTES");

        ByteBuffer buf = ByteBuffer.allocate(leadingCfgBytes).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(0, 92003);
        buf.putInt(12, 750);
        buf.putInt(32, 150);
        buf.put(19, (byte) 1); // canMove
        buf.put(20, (byte) 1); // canBreak

        buf.putInt(baseFixedBytes, 99003);
        buf.putInt(baseFixedBytes + 4, 400);

        int leadingBase = baseCfgBytes;
        buf.putInt(leadingBase, 2000);
        buf.put(leadingBase + 4, (byte) 1); // checkTargetState

        EffectConfig cfg = invokeParse("parseSkillModelLeadingCfg", ByteString.copyFrom(buf.array()));
        assertNotNull(cfg);
        assertEquals(92003, cfg.getEffectId());
        assertEquals(EffectConfig.EffectType.LEADING, cfg.getEffectType());
        assertEquals(2000, cfg.getDuration());
        assertTrue(cfg.isLeadingCheckTargetState());
        assertTrue(cfg.isEffectCanMove());
        assertTrue(cfg.isEffectCanBreak());
        assertEquals(150, cfg.getTriggerDelay());
        assertEquals(0.75f, cfg.getTriggerChance());
        assertEquals(99003, cfg.getEndNextEffectIds().get(0));
        assertEquals(400, cfg.getEndNextEffects().get(0).getDelayMs());
    }

    @Test
    @DisplayName("parseSkillModelLinkCfg：应解析断链/完成链与起点语义")
    void parseSkillModelLinkCfgShouldMapBreakAndFinishChains() throws Exception {
        int linkCfgBytes = getIntConstant("C_LINK_CFG_BYTES");
        int baseCfgBytes = getIntConstant("C_BASE_CFG_BYTES");
        int nextEffectCfgBytes = getIntConstant("C_NEXT_EFFECT_CFG_BYTES");
        int maxNext = getIntConstant("C_MAX_NEXT");

        ByteBuffer buf = ByteBuffer.allocate(linkCfgBytes).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(0, 92004);
        buf.putInt(12, 1000);
        buf.putInt(32, 80);

        int linkBase = baseCfgBytes;
        buf.put(linkBase + 12, (byte) 1); // canBeBreak
        buf.putInt(linkBase + 16, 0);     // fixed beginPos
        buf.putInt(linkBase + 24, 666);   // farthestDistance
        buf.putInt(linkBase + 28, 777);   // lastTime

        int breakListOff = linkBase + 32;
        int finishListOff = breakListOff + (nextEffectCfgBytes * maxNext);
        buf.putInt(breakListOff, 99011);
        buf.putInt(breakListOff + 4, 300);
        buf.putInt(breakListOff + 8, 88011);
        buf.putInt(finishListOff, 99022);
        buf.putInt(finishListOff + 4, 0);

        EffectConfig cfg = invokeParse("parseSkillModelLinkCfg", ByteString.copyFrom(buf.array()));
        assertNotNull(cfg);
        assertEquals(92004, cfg.getEffectId());
        assertEquals(EffectConfig.EffectType.LINK, cfg.getEffectType());
        assertTrue(cfg.isLinkCanBeBreak());
        assertFalse(cfg.isLinkUseCasterPosAsStartPoint());
        assertEquals(666.0f, cfg.getRange());
        assertEquals(777, cfg.getDuration());
        assertEquals(80, cfg.getTriggerDelay());
        assertEquals(99011, cfg.getLinkBreakNextEffectIds().get(0));
        assertEquals(300, cfg.getLinkBreakNextEffects().get(0).getDelayMs());
        assertEquals(88011, cfg.getLinkBreakNextEffects().get(0).getDependedArr().get(0));
        assertEquals(99022, cfg.getLinkFinishNextEffectIds().get(0));
    }

    @Test
    @DisplayName("parseNewSkillCfg：应解析 ConsumeCP、TargetCate 与 root effect 列表")
    void parseNewSkillCfgShouldMapConsumeCpTargetCateAndRootEffects() throws Exception {
        int newSkillCfgBytes = getIntConstant("C_NEW_SKILL_CFG_BYTES");
        int newSkillFixedBytes = getIntConstant("C_NEW_SKILL_FIXED_BYTES");

        ByteBuffer buf = ByteBuffer.allocate(newSkillCfgBytes).order(ByteOrder.LITTLE_ENDIAN);
        // 偏移对齐 C++ SSNewSkillCfg（FBAll_Const.h:2392-2416）
        buf.putInt(0, 92005);
        buf.putInt(4, SkillType.BUFF.getCode());
        buf.put(8, (byte) 0);                       // bIfNomalAttack = false
        buf.put(9, (byte) 1);                       // bIsConsumeSkill
        buf.putInt(12, SkillConfig.ReleaseWay.NEED_TARGET.getCode());
        buf.putInt(16, 3);                          // n32UpgradeLevel
        buf.putInt(20, 12);                         // n32UseMP
        buf.putInt(24, 34);                         // n32UseHP
        buf.putInt(28, 56);                         // n32UseCP
        buf.putInt(32, 120);                        // n32PrepareMilsec
        buf.putInt(36, 450);                        // n32CoolDown
        buf.putInt(40, 230);                        // n32ReleaseMilsec
        buf.putInt(44, 340);                        // n32SkillLastTime
        buf.putFloat(48, 678.0f);                   // fReleaseDist
        buf.put(60, (byte) 0);
        buf.put(61, (byte) 1);
        buf.put(62, (byte) 1);
        buf.put(64, (byte) 1);                      // bIfImpact（瞬发判据）
        buf.putInt(68, SkillConfig.SkillTargetCate.ALL_FRIEND_UNIT.getCode());

        buf.putInt(newSkillFixedBytes, 99031);
        buf.putInt(newSkillFixedBytes + 4, 200);
        buf.putInt(newSkillFixedBytes + 8, 88031);

        SkillConfig cfg = invokeSkillParse("parseNewSkillCfg", ByteString.copyFrom(buf.array()));
        assertNotNull(cfg);
        assertEquals(92005, cfg.getSkillId());
        assertEquals(SkillType.BUFF, cfg.getSkillType());
        assertEquals(3, cfg.getSkillLevel());
        assertEquals(12, cfg.getManaCost());
        assertEquals(34, cfg.getHealthCost());
        assertEquals(56, cfg.getConsumeCp());
        assertEquals(120, cfg.getPrepareDuration());
        assertEquals(230, cfg.getReleaseDuration());
        assertEquals(340, cfg.getLastingDuration());
        assertEquals(450, cfg.getCooldownTime());
        assertEquals(SkillConfig.ReleaseWay.NEED_TARGET, cfg.getReleaseWay());
        assertEquals(678.0f, cfg.getCastRange());
        assertFalse(cfg.isAffectBuilding());
        assertTrue(cfg.isAffectHero());
        assertTrue(cfg.isAffectMonster());
        assertEquals(SkillConfig.ReleaseWay.NEED_TARGET, cfg.getReleaseWay());
        assertEquals(SkillConfig.SkillTargetCate.ALL_FRIEND_UNIT, cfg.getSkillTargetCate());
        assertEquals(SkillConfig.SkillTargetCate.ALL_FRIEND_UNIT, cfg.getEffectiveSkillTargetCate());
        assertTrue(cfg.isRequiresTarget(), "解析后的 requiresTarget 不应把 target cate 擦成 NONE");
        assertEquals(List.of(99031), cfg.getEffectModelIds());

        EffectConfig effect = new EffectConfig();
        effect.setEffectId(99031);
        effect.setEffectName("root-effect");
        effect.setEffectType(EffectConfig.EffectType.BUFF);
        mgr.registerEffectConfig(effect);
        invokeHydrate(cfg);
        assertEquals(1, cfg.getEffects().size());
        assertEquals(99031, cfg.getEffects().get(0).getEffectId());
    }

    private static int getIntConstant(String fieldName) throws Exception {

        Field field = SkillConfigManager.class.getDeclaredField(fieldName);
        field.setAccessible(true);
        return field.getInt(null);
    }

    private static EffectConfig invokeParse(String methodName, ByteString raw) throws Exception {
        Method method = SkillConfigManager.class.getDeclaredMethod(methodName, ByteString.class);
        method.setAccessible(true);
        return (EffectConfig) method.invoke(mgr, raw);
    }

    private static SkillConfig invokeSkillParse(String methodName, ByteString raw) throws Exception {
        Method method = SkillConfigManager.class.getDeclaredMethod(methodName, ByteString.class);
        method.setAccessible(true);
        return (SkillConfig) method.invoke(mgr, raw);
    }

    private static void invokeHydrate(SkillConfig cfg) throws Exception {
        Method method = SkillConfigManager.class.getDeclaredMethod("hydrateSkillConfigEffects", SkillConfig.class);
        method.setAccessible(true);
        method.invoke(mgr, cfg);
    }
}

