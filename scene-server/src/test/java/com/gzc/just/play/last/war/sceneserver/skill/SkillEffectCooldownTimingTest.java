package com.gzc.just.play.last.war.sceneserver.skill;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.spy;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleComponent;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGatewayHandle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGatewayImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillTargetCate;
import com.gzc.just.play.last.war.sceneserver.config.TargetType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfig;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;

@DisplayName("Skill effect级冷却时机回归")
class SkillEffectCooldownTimingTest {

    private static final class Recording {
        private final BattleSession session;

        private final List<Long> notifySkillInfoHeroGuids = new ArrayList<>();

        private Recording(long battleId, String battleName) {
            BattleComponent component =
                BattleSessions.createComponent(battleId, battleName, SceneBattleType.MATCH);
            session = component.battleSession();
            // 通知句柄已改为后置 bind，录制入口 SHALL 经 spy 注入实际承载者。
            BattleNotifyGatewayImpl spy = spy(session.getNotifyGateway());
            doAnswer(invocation -> {
                notifySkillInfoHeroGuids.add(invocation.getArgument(0));
                return null;
            }).when(spy).notifySkillInfoChanged(anyLong());
            ((BattleNotifyGatewayHandle) session.getCapabilityBundle().getNotifyGateway())
                .bindNotifyGateway(spy);
        }
    }

    // 注：被动配置改为进程级单例（Spring bean）后随 session 走，测试间不需要清理全局实例

    @Test
    @DisplayName("delay effect：应在effect begin时才进入冷却并触发NotifySkillInfo")
    void delayedEffectShouldApplyCooldownAndNotifySkillInfoWhenEffectBegins() {
        Recording rec = new Recording(97101L, "effect-cooldown-delay");
        BattleSession session = rec.session;
        Hero hero = createHero(97102L, 101L, session);
        session.getCapabilityBundle().registerUnit(hero);

                Skill skill = new Skill(buildSelfSkill(97111, 1000, List.of(buildDelayedHealEffect(97121, 500,
            true))), hero, QuerySupport.access());
        try {
            assertTrue(skill.startCast(1000L, null, 0, 0, 0));
            assertEquals(0L, skill.getRemainingCooldown(1000L), "delay effect 未 begin 前不应提前进 CD");
            assertTrue(rec.notifySkillInfoHeroGuids.isEmpty(), "delay effect 未 begin 前不应提前触发 NotifySkillInfo");

            session.getEffectManager().tick(1499L, 499);
            assertEquals(0L, skill.getRemainingCooldown(1499L));
            assertTrue(rec.notifySkillInfoHeroGuids.isEmpty());

            session.getEffectManager().tick(1500L, 1);
            assertEquals(1000L, skill.getRemainingCooldown(1500L), "effect begin 时应按当前时刻开始技能冷却");
            assertEquals(List.of(hero.getObjectId()), rec.notifySkillInfoHeroGuids,
                "effect begin 时应补发一次实时 NotifySkillInfo");
        } finally {
            session.getCapabilityBundle().unregisterUnit(hero.getObjectId(), "test-end");
        }
    }

    @Test
    @DisplayName("Switch effect：即使配置了bIsCoolDown，也不应进入冷却")
    void switchEffectShouldDisableCooldownForCurrentCast() {
        Recording rec = new Recording(97201L, "effect-cooldown-switch");
        BattleSession session = rec.session;
        Hero hero = createHero(97202L, 102L, session);
        session.getCapabilityBundle().registerUnit(hero);

        PassiveSkillConfig passiveCfg = new PassiveSkillConfig();
        passiveCfg.setPassiveSkillId(97231);
        session.getCapabilityBundle().getPassiveSkillConfig().register(passiveCfg);

        EffectConfig switchEffect = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        switchEffect.setEffectId(97221);
        switchEffect.setEffectName("switch-no-cd");
        switchEffect.setEffectType(EffectType.SWITCH);
        switchEffect.setCooldownEnabled(true);
        switchEffect.setSwitchPassiveSkillIds(List.of(97231));

        Skill skill = new Skill(buildSelfSkill(97211, 1000, List.of(switchEffect)), hero, QuerySupport.access());
        try {
            assertTrue(skill.startCast(2000L, null, 0, 0, 0));
            assertEquals(0L, skill.getRemainingCooldown(2000L),
                "Switch Begin 会先关闭 bIfCanCooldown，不应因为 bIsCoolDown=true 而进入 CD");
            assertTrue(rec.notifySkillInfoHeroGuids.isEmpty(),
                "Switch effect 不应触发冷却型 NotifySkillInfo");
        } finally {
            session.getCapabilityBundle().unregisterUnit(hero.getObjectId(), "test-end");
        }
    }

    private static SkillConfig buildSelfSkill(int skillId, int cooldownMs, List<EffectConfig> effects) {
        SkillConfig cfg = new SkillConfig(skillId, "skill-" + skillId,
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setSkillType(SkillType.SINGLE_TARGET);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setCooldownTime(cooldownMs);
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

    private static EffectConfig buildDelayedHealEffect(int effectId, int triggerDelayMs, boolean cooldownEnabled) {
        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(effectId);
        cfg.setEffectName("delay-heal-" + effectId);
        cfg.setEffectType(EffectType.HEAL);
        cfg.setTargetType(TargetType.SELF);
        cfg.setBaseValue(1);
        cfg.setTriggerChance(1.0f);
        cfg.setTriggerDelay(triggerDelayMs);
        cfg.setCooldownEnabled(cooldownEnabled);
        return cfg;
    }

    private static Hero createHero(long heroGuid, long playerGuid, BattleSession session) {
        Hero hero =
            new Hero(heroGuid, playerGuid, 13001, "HeroCooldown", "P1", GameObjectCamp.CAMP_1, 1000, 100,
                session.getCapabilityBundle());
        QuerySupport.unitQuery().getCombatAccess(hero).initialize(hero);
        hero.setVisible(true);
        hero.setActive(true);
        hero.setCurrentMana(100);
        return hero;
    }
}
