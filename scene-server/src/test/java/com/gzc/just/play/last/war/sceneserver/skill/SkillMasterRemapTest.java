package com.gzc.just.play.last.war.sceneserver.skill;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyInt;
import static org.mockito.Mockito.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleComponent;
import com.gzc.just.play.last.war.sceneserver.battle.effect.BattleEffectManager;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveSkillConfigService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCommandAccessImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillTargetCate;
import com.gzc.just.play.last.war.sceneserver.config.TargetType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfig;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTargetType;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTriggerType;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;

@DisplayName("Skill 主链父英雄重映射回归测试")
class SkillMasterRemapTest {

    private static final class Recording {
        private final BattleSession session;

        private final List<SkillEffect> recordedEffects = new ArrayList<>();

        private Recording(long battleId, String battleName) {
            BattleComponent component =
                BattleSessions.createComponent(battleId, battleName, SceneBattleType.MATCH);
            session = component.battleSession();
            // 命令入口已改为后置 bind，效果录制 SHALL 经 spy 注入实际承载者。
            BattleEffectManager spy = spy(session.getEffectManager());
            doAnswer(invocation -> {
                SkillEffect effect = invocation.getArgument(0);
                if (effect != null) {
                    recordedEffects.add(effect);
                }
                return null;
            }).when(spy).addEffect(any(), anyLong(), anyInt());
            ((BattleCommandAccessImpl) session.getCapabilityBundle().getCommandAccess())
                .bindEffectManager(spy);
        }
    }

    // 注：被动配置改为进程级单例（Spring bean）后随 session 走，测试间不需要清理全局实例

    @Test
    @DisplayName("startCast：召唤物释放技能时，主效果与 USE_SKILL 被动都应重映射到父英雄")
    void startCastShouldRemapSummonCasterToHeroForMainEffectsAndUseSkillPassive() {
        Recording rec = new Recording(98100L, "skill-master-remap-main");
        BattleSession session = rec.session;

        GameUnit hero = mockUnit(98101L, true, 0L, session);
        when(hero.getPosX()).thenReturn((double) (101));
        when(hero.getPosY()).thenReturn((double) (0));
        when(hero.getPosZ()).thenReturn((double) (202));
        when(hero.getDirectionX()).thenReturn((float) (0));
        when(hero.getDirectionY()).thenReturn((float) (0));
        when(hero.getDirectionZ()).thenReturn((float) (1));

        GameUnit summon = mockUnit(98102L, false, hero.getObjectId(), session);
        when(summon.getPosX()).thenReturn((double) (7));
        when(summon.getPosY()).thenReturn((double) (0));
        when(summon.getPosZ()).thenReturn((double) (8));
        when(summon.getDirectionX()).thenReturn((float) (1));
        when(summon.getDirectionY()).thenReturn((float) (0));
        when(summon.getDirectionZ()).thenReturn((float) (0));

        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(summon);

        int passiveEffectId = 98111;
        EffectConfig passiveEffectCfg = healEffect(passiveEffectId, "use-skill-passive-heal");
        session.getCapabilityBundle().getSkillConfig().registerEffectConfig(passiveEffectCfg);

        int passiveSkillId = 98121;
        PassiveSkillConfig passiveCfg = new PassiveSkillConfig();
        passiveCfg.setPassiveSkillId(passiveSkillId);
        new PassiveSkillConfigService().addTriggerType(passiveCfg, PassiveSkillTriggerType.USE_SKILL);
        new PassiveSkillConfigService().setTriggerRatePermille(passiveCfg, 1000);
        new PassiveSkillConfigService().setTargetType(passiveCfg, PassiveSkillTargetType.SELF);
        new PassiveSkillConfigService().setTriggerNextEffectIds(passiveCfg, List.of(passiveEffectId));
        session.getCapabilityBundle().getPassiveSkillConfig().register(passiveCfg);
        session.getPassiveSkillManager().addPassiveSkill(hero, passiveSkillId, 900L);

        int mainEffectId = 98112;
        Skill skill = new Skill(
            instantSelfSkill(98131, "summon-cast-skill",
                List.of(healEffect(mainEffectId, "main-heal"))), summon, QuerySupport.access());

        try {
            assertTrue(skill.startCast(1000L, null, 0, 0, 0));

            SkillEffect passiveTriggered = findEffectById(rec.recordedEffects, passiveEffectId);
            SkillEffect mainEffect = findEffectById(rec.recordedEffects, mainEffectId);

            assertNotNull(passiveTriggered, "父英雄上的 USE_SKILL 被动应被召唤物施法触发");
            assertNotNull(mainEffect, "主技能效果应被创建并交给 battle effect manager");
            assertSame(hero, passiveTriggered.getCaster(), "被动展开的效果施法者应重映射到父英雄");
            assertSame(hero, mainEffect.getCaster(), "主技能效果施法者应重映射到父英雄");
            assertSame(skill, mainEffect.getSourceSkill(), "主技能效果应保留源技能上下文");
        } finally {
            session.getCapabilityBundle().unregisterUnit(summon.getObjectId(), "test-end");
            session.getCapabilityBundle().unregisterUnit(hero.getObjectId(), "test-end");
        }
    }

    @Test
    @DisplayName("heartBeat：引导/间隔效果也应沿父英雄重映射展开")
    void heartBeatShouldRemapSummonCasterToHeroForIntervalEffects() {
        Recording rec = new Recording(98200L, "skill-master-remap-interval");
        BattleSession session = rec.session;

        GameUnit hero = mockUnit(98201L, true, 0L, session);
        when(hero.getPosX()).thenReturn((double) (0));
        when(hero.getPosY()).thenReturn((double) (0));
        when(hero.getPosZ()).thenReturn((double) (0));
        when(hero.getDirectionX()).thenReturn((float) (0));
        when(hero.getDirectionY()).thenReturn((float) (0));
        when(hero.getDirectionZ()).thenReturn((float) (1));

        GameUnit summon = mockUnit(98202L, false, hero.getObjectId(), session);
        when(summon.getPosX()).thenReturn((double) (3));
        when(summon.getPosY()).thenReturn((double) (0));
        when(summon.getPosZ()).thenReturn((double) (4));
        when(summon.getDirectionX()).thenReturn((float) (1));
        when(summon.getDirectionY()).thenReturn((float) (0));
        when(summon.getDirectionZ()).thenReturn((float) (0));

        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(summon);

        int intervalEffectId = 98211;
        SkillConfig cfg = new SkillConfig(98231, "channel-interval-remap",
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setSkillType(SkillType.SINGLE_TARGET);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setCooldownTime(0);
        cfg.setRequiresTarget(false);
        cfg.setSkillTargetCate(SkillTargetCate.SELF);
        cfg.setInstant(true);
        cfg.setPrepareDuration(0);
        cfg.setReleaseDuration(0);
        cfg.setUsingDuration(200);
        cfg.setLastingDuration(0);
        cfg.setChanneling(true);
        cfg.setIntervalTime(50);
        cfg.setIntervalEffects(List.of(healEffect(intervalEffectId, "interval-heal")));

        Skill skill = new Skill(cfg, summon, QuerySupport.access());

        try {
            assertTrue(skill.startCast(2000L, null, 0, 0, 0));

            rec.recordedEffects.clear();
            skill.heartBeat(2000L, 0);
            skill.heartBeat(2050L, 50);

            SkillEffect intervalEffect = findEffectById(rec.recordedEffects, intervalEffectId);
            assertNotNull(intervalEffect, "引导/间隔效果应在 USING tick 被创建");
            assertSame(hero, intervalEffect.getCaster(), "间隔效果施法者也应重映射到父英雄");
            assertSame(skill, intervalEffect.getSourceSkill(), "间隔效果应保留源技能上下文");
        } finally {
            session.getCapabilityBundle().unregisterUnit(summon.getObjectId(), "test-end");
            session.getCapabilityBundle().unregisterUnit(hero.getObjectId(), "test-end");
        }
    }

    @Test
    @DisplayName("活跃沉默：isSilenced=true 应阻止非普攻 startCast")
    void silencedShouldBlockNonNormalSkillStartCast() {
        Recording rec = new Recording(98300L, "skill-silenced");
        BattleSession session = rec.session;

        GameUnit caster = mockUnit(98301L, true, 0L, session);
        when(caster.getPosX()).thenReturn((double) (9));
        when(caster.getPosY()).thenReturn((double) (0));
        when(caster.getPosZ()).thenReturn((double) (9));
        when(caster.getDirectionX()).thenReturn((float) (0));
        when(caster.getDirectionY()).thenReturn((float) (0));
        when(caster.getDirectionZ()).thenReturn((float) (1));
        when(caster.isSilenced()).thenReturn(true);

        session.getCapabilityBundle().registerUnit(caster);

        int effectId = 98311;
        Skill skill = new Skill(
            instantSelfSkill(98321, "silenced-skill",
                List.of(healEffect(effectId, "silenced-heal"))), caster, QuerySupport.access());

        try {
            assertFalse(skill.startCast(3000L, null, 0, 0, 0), "活跃沉默应阻止非普攻技能起手");
            assertTrue(rec.recordedEffects.isEmpty(), "活跃沉默场景下不应创建主效果");
        } finally {
            session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "test-end");
        }
    }

    private static SkillConfig instantSelfSkill(int skillId, String skillName, List<EffectConfig> effects) {

        SkillConfig cfg = new SkillConfig(skillId, skillName,
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setSkillType(SkillType.SINGLE_TARGET);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setCooldownTime(0);
        cfg.setRequiresTarget(false);
        cfg.setSkillTargetCate(SkillTargetCate.SELF);
        cfg.setInstant(true);
        cfg.setPrepareDuration(0);
        cfg.setReleaseDuration(0);
        cfg.setUsingDuration(0);
        cfg.setLastingDuration(0);
        cfg.setEffects(effects);
        return cfg;
    }

    private static EffectConfig healEffect(int effectId, String effectName) {
        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(effectId);
        cfg.setEffectType(EffectType.HEAL);
        cfg.setEffectName(effectName);
        cfg.setTriggerChance(1.0f);
        cfg.setBaseValue(1);
        cfg.setTargetType(TargetType.SELF);
        return cfg;
    }

    private static SkillEffect findEffectById(List<SkillEffect> effects, int effectId) {
        if (effects == null) {
            return null;
        }
        for (SkillEffect effect : effects) {
            if (effect != null && effect.getConfig() != null && effect.getConfig().getEffectId() == effectId) {
                return effect;
            }
        }
        return null;
    }

    private static GameUnit mockUnit(long objGuid, boolean hero, long masterGuid, BattleSession session) {
        GameUnit unit = mock(GameUnit.class);
        when(unit.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(unit.getObjectId()).thenReturn(objGuid);
        when(unit.getMasterGuid()).thenReturn(masterGuid);
        when(unit.getObjectType()).thenReturn(hero ? GameObjectType.HERO : GameObjectType.NPC);
        when(unit.isDead()).thenReturn(false);
        when(unit.isDestroyed()).thenReturn(false);
        when(unit.isReliving()).thenReturn(false);
        when(unit.isStunned()).thenReturn(false);
        when(unit.isSilenced()).thenReturn(false);
        when(unit.isBlinded()).thenReturn(false);
        when(unit.isDisarmed()).thenReturn(false);
        when(unit.getCurrentMana()).thenReturn(1000);
        when(unit.getCurrentHealth()).thenReturn(1000);
        when(unit.getCooldownReducePermille()).thenReturn(0);
        when(unit.getAttackSpeed()).thenReturn(100);
        when(unit.isActive()).thenReturn(true);

        return unit;
    }
}
