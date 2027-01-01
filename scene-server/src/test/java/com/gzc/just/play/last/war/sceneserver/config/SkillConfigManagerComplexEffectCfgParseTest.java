package com.gzc.just.play.last.war.sceneserver.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.config.cs.SSNewSkillCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelEmitCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelLeadingCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelLinkCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelRangeCfg;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillTypeService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.skill.SkillType;

@DisplayName("SkillConfigManager 复杂效果配置解析测试")
class SkillConfigManagerComplexEffectCfgParseTest {

    /** 该用例只验证解析方法本身，进程级单例在容器场景由 Spring 注入；这里显式 new 一份专供本用例。 */
    private static final SkillConfigManager SKILL_CONFIG_MANAGER = new SkillConfigManager(new CampRelationService(
        new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(), new SkillTypeService());

    @Test
    @DisplayName("toEmitEffectConfig：应解析 AUTO_FIND 与投射物关键字段")
    void parseSkillModelEmitCfgShouldMapAutoFindFields() throws Exception {
        SSkillModelEmitCfg src = new SSkillModelEmitCfg();
        src.skillModelID = 92001;
        src.isCoolDown = true;
        src.triggerRate = 500;
        src.ifAffectBuilding = false;
        src.ifAffectHero = true;
        src.ifAffectMonster = false;
        src.targetType = 1;          // ALLY
        src.releaseTimeDelay = 120;

        src.skillModelList[0].skillEffectID = 99001;
        src.skillModelList[0].delay = 250;
        src.skillModelList[0].dependedArr[0] = 88001;

        src.emitType = 7;                    // AUTO_FIND
        src.projFlySpeed = 345;
        src.flyPar1 = 3;                     // bounceMaxCount
        src.flyPar2 = 456;                   // bounceSearchRange
        src.flyPar3 = 2;
        src.isPenetrate = true;
        src.projectileLifeTime = 789;
        src.projectileCollideRadius = 12;
        src.projectileNum = 4;
        src.projectileAngle = 15;

        EffectConfig cfg = invokeParse("toEmitEffectConfig", SSkillModelEmitCfg.class, src);
        assertNotNull(cfg);
        assertEquals(92001, cfg.getEffectId());
        assertEquals(EffectType.FLY, cfg.getEffectType());
        assertEquals(FlyEmitType.AUTO_FIND, cfg.getFlyEmitType());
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
        assertEquals(TargetType.ALLY, cfg.getTargetType());
        assertEquals(99001, cfg.getHitNextEffectIds().get(0));

        assertEquals(250, cfg.getHitNextEffects().get(0).getDelayMs());
        assertEquals(88001, cfg.getHitNextEffects().get(0).getDependedArr().get(0));
    }

    @Test
    @DisplayName("toRangeEffectConfig：应解析范围形状、次数、前摇与表现标志")
    void parseSkillModelRangeCfgShouldMapCoreFields() throws Exception {
        SSkillModelRangeCfg src = new SSkillModelRangeCfg();
        src.skillModelID = 92002;
        src.triggerRate = 1000;
        src.releaseTimeDelay = 300;

        src.skillModelList[0].skillEffectID = 99002;
        src.skillModelList[0].delay = 0;

        src.skillAOECate = 3;       // FIX_DIST_EX
        src.rangeInterval = 800;
        src.rangeTimes = 2;
        src.skillShapeType = 3;     // SECTOR
        src.rangePar1 = 120;
        src.rangePar2 = 90;
        src.maxEffectObj = 5;
        src.lifeTime = 5000;
        src.releaseDist = 250;
        src.ifHasEffect = true;

        EffectConfig cfg = invokeParse("toRangeEffectConfig", SSkillModelRangeCfg.class, src);
        assertNotNull(cfg);
        assertEquals(92002, cfg.getEffectId());
        assertEquals(EffectType.RANGE, cfg.getEffectType());
        assertEquals(SkillAOECate.FIX_DIST_EX, cfg.getSkillAoeCate());
        assertEquals(RangeShapeType.SECTOR, cfg.getRangeShapeType());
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
    @DisplayName("toLeadingEffectConfig：应解析引导时长、目标检查与打断/移动标志")
    void parseSkillModelLeadingCfgShouldMapCoreFields() throws Exception {
        SSkillModelLeadingCfg src = new SSkillModelLeadingCfg();
        src.skillModelID = 92003;
        src.triggerRate = 750;
        src.releaseTimeDelay = 150;
        src.isCanMove = true;
        src.isCanBreak = true;

        src.skillModelList[0].skillEffectID = 99003;
        src.skillModelList[0].delay = 400;

        src.leadingTime = 2000;
        src.isCheckTargetSta = true;

        EffectConfig cfg = invokeParse("toLeadingEffectConfig", SSkillModelLeadingCfg.class, src);
        assertNotNull(cfg);
        assertEquals(92003, cfg.getEffectId());
        assertEquals(EffectType.LEADING, cfg.getEffectType());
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
    @DisplayName("toLinkEffectConfig：应解析断链/完成链与起点语义")
    void parseSkillModelLinkCfgShouldMapBreakAndFinishChains() throws Exception {
        SSkillModelLinkCfg src = new SSkillModelLinkCfg();
        src.skillModelID = 92004;
        src.triggerRate = 1000;
        src.releaseTimeDelay = 80;

        src.ifCanBeBreak = true;
        src.startPointType = 0;     // fixed beginPos
        src.farthestDistance = 666;
        src.lastTime = 777;

        src.breakModelList[0].skillEffectID = 99011;
        src.breakModelList[0].delay = 300;
        src.breakModelList[0].dependedArr[0] = 88011;
        src.finishModelList[0].skillEffectID = 99022;
        src.finishModelList[0].delay = 0;

        EffectConfig cfg = invokeParse("toLinkEffectConfig", SSkillModelLinkCfg.class, src);
        assertNotNull(cfg);
        assertEquals(92004, cfg.getEffectId());
        assertEquals(EffectType.LINK, cfg.getEffectType());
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
    @DisplayName("toSkillConfig：应解析 ConsumeCP、TargetCate 与 root effect 列表")
    void parseNewSkillCfgShouldMapConsumeCpTargetCateAndRootEffects() throws Exception {
        SSNewSkillCfg src = new SSNewSkillCfg();
        src.skillID = 92005;
        src.skillType = SkillType.BUFF.getCode();
        src.ifNomalAttack = false;
        src.isConsumeSkill = true;
        src.releaseWay = ReleaseWay.NEED_TARGET.getCode();
        src.upgradeLevel = 3;
        src.useMP = 12;
        src.useHP = 34;
        src.useCP = 56;
        src.prepareMilsec = 120;
        src.coolDown = 450;
        src.releaseMilsec = 230;
        src.skillLastTime = 340;
        src.releaseDist = 678.0f;
        src.ifAffectBuilding = false;
        src.ifAffectHero = true;
        src.ifAffectMonster = true;
        src.ifImpact = true;                        // bIfImpact（瞬发判据）
        src.skillTargetCate = SkillTargetCate.ALL_FRIEND_UNIT.getCode();
        src.skillModelList[0].skillEffectID = 99031;
        src.skillModelList[0].delay = 200;
        src.skillModelList[0].dependedArr[0] = 88031;

        SkillConfig cfg = invokeSkillParse("toSkillConfig", src);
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
        assertEquals(ReleaseWay.NEED_TARGET, cfg.getReleaseWay());
        assertEquals(678.0f, cfg.getCastRange());
        assertFalse(cfg.isAffectBuilding());
        assertTrue(cfg.isAffectHero());
        assertTrue(cfg.isAffectMonster());
        assertEquals(ReleaseWay.NEED_TARGET, cfg.getReleaseWay());
        assertEquals(SkillTargetCate.ALL_FRIEND_UNIT, cfg.getSkillTargetCate());
        assertEquals(SkillTargetCate.ALL_FRIEND_UNIT, cfg.getEffectiveSkillTargetCate());
        assertTrue(cfg.isRequiresTarget(), "解析后的 requiresTarget 不应把 target cate 擦成 NONE");
        assertEquals(List.of(99031), cfg.getEffectModelIds());

        EffectConfig effect = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        effect.setEffectId(99031);
        effect.setEffectName("root-effect");
        effect.setEffectType(EffectType.BUFF);
        SKILL_CONFIG_MANAGER.registerEffectConfig(effect);
        invokeHydrate(cfg);
        assertEquals(1, cfg.getEffects().size());
        assertEquals(99031, cfg.getEffects().get(0).getEffectId());
    }

    private static EffectConfig invokeParse(String methodName, Class<?> paramType, Object src) throws Exception {
        Method method = SkillConfigManager.class.getDeclaredMethod(methodName, paramType);
        method.setAccessible(true);
        return (EffectConfig) method.invoke(SKILL_CONFIG_MANAGER, src);
    }

    private static SkillConfig invokeSkillParse(String methodName, SSNewSkillCfg src) throws Exception {
        Method method = SkillConfigManager.class.getDeclaredMethod(methodName, SSNewSkillCfg.class);
        method.setAccessible(true);
        return (SkillConfig) method.invoke(SKILL_CONFIG_MANAGER, src);
    }

    private static void invokeHydrate(SkillConfig cfg) throws Exception {
        Method method = SkillConfigManager.class.getDeclaredMethod("hydrateSkillConfigEffects", SkillConfig.class);
        method.setAccessible(true);
        method.invoke(SKILL_CONFIG_MANAGER, cfg);
    }
}
