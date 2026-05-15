package com.gzc.just.play.last.war.sceneserver.skill;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfig;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfigManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Skill effect级冷却时机回归")
class SkillEffectCooldownTimingTest {

    private static final class RecordingSession extends BattleSession {
        private final List<Long> notifySkillInfoHeroGuids = new ArrayList<>();

        private RecordingSession(long battleId, String battleName) {
            super(battleId, battleName);
        }

        @Override
        public void notifySkillInfoChanged(long heroObjGuid) {
            notifySkillInfoHeroGuids.add(heroObjGuid);
        }
    }

    @AfterEach
    void cleanup() {
        PassiveSkillConfigManager.getInstance().clearAll();
    }

    @Test
    @DisplayName("delay effect：应在effect begin时才进入冷却并触发NotifySkillInfo")
    void delayedEffectShouldApplyCooldownAndNotifySkillInfoWhenEffectBegins() {
        RecordingSession session = new RecordingSession(97101L, "effect-cooldown-delay");
        Hero hero = createHero(97102L, 101L);
        session.registerUnit(hero);

        Skill skill = new Skill(buildSelfSkill(97111, 1000, List.of(buildDelayedHealEffect(97121, 500, true))), hero);
        try {
            assertTrue(skill.startCast(1000L, null, 0, 0, 0));
            assertEquals(0L, skill.getRemainingCooldown(1000L), "delay effect 未 begin 前不应提前进 CD");
            assertTrue(session.notifySkillInfoHeroGuids.isEmpty(), "delay effect 未 begin 前不应提前触发 NotifySkillInfo");

            session.getEffectManager().tick(1499L, 499);
            assertEquals(0L, skill.getRemainingCooldown(1499L));
            assertTrue(session.notifySkillInfoHeroGuids.isEmpty());

            session.getEffectManager().tick(1500L, 1);
            assertEquals(1000L, skill.getRemainingCooldown(1500L), "effect begin 时应按当前时刻开始技能冷却");
            assertEquals(List.of(hero.getObjectId()), session.notifySkillInfoHeroGuids,
                    "effect begin 时应补发一次实时 NotifySkillInfo");
        } finally {
            session.unregisterUnit(hero.getObjectId(), "test-end");
        }
    }

    @Test
    @DisplayName("Switch effect：即使配置了bIsCoolDown，也不应进入冷却")
    void switchEffectShouldDisableCooldownForCurrentCast() {
        RecordingSession session = new RecordingSession(97201L, "effect-cooldown-switch");
        Hero hero = createHero(97202L, 102L);
        session.registerUnit(hero);

        PassiveSkillConfig passiveCfg = new PassiveSkillConfig();
        passiveCfg.setPassiveSkillId(97231);
        PassiveSkillConfigManager.getInstance().register(passiveCfg);

        EffectConfig switchEffect = new EffectConfig();
        switchEffect.setEffectId(97221);
        switchEffect.setEffectName("switch-no-cd");
        switchEffect.setEffectType(EffectConfig.EffectType.SWITCH);
        switchEffect.setCooldownEnabled(true);
        switchEffect.setSwitchPassiveSkillIds(List.of(97231));

        Skill skill = new Skill(buildSelfSkill(97211, 1000, List.of(switchEffect)), hero);
        try {
            assertTrue(skill.startCast(2000L, null, 0, 0, 0));
            assertEquals(0L, skill.getRemainingCooldown(2000L),
                    "Switch Begin 会先关闭 bIfCanCooldown，不应因为 bIsCoolDown=true 而进入 CD");
            assertTrue(session.notifySkillInfoHeroGuids.isEmpty(),
                    "Switch effect 不应触发冷却型 NotifySkillInfo");
        } finally {
            session.unregisterUnit(hero.getObjectId(), "test-end");
        }
    }

    private static SkillConfig buildSelfSkill(int skillId, int cooldownMs, List<EffectConfig> effects) {
        SkillConfig cfg = new SkillConfig(skillId, "skill-" + skillId);
        cfg.setSkillType(SkillType.SINGLE_TARGET);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setCooldownTime(cooldownMs);
        cfg.setRequiresTarget(false);
        cfg.setSkillTargetCate(SkillConfig.SkillTargetCate.SELF);
        cfg.setInstant(true);
        cfg.setPrepareDuration(0);
        cfg.setReleaseDuration(0);
        cfg.setUsingDuration(0);
        cfg.setLastingDuration(0);
        cfg.setEffects(effects);
        return cfg;
    }

    private static EffectConfig buildDelayedHealEffect(int effectId, int triggerDelayMs, boolean cooldownEnabled) {
        EffectConfig cfg = new EffectConfig();
        cfg.setEffectId(effectId);
        cfg.setEffectName("delay-heal-" + effectId);
        cfg.setEffectType(EffectConfig.EffectType.HEAL);
        cfg.setTargetType(EffectConfig.TargetType.SELF);
        cfg.setBaseValue(1);
        cfg.setTriggerChance(1.0f);
        cfg.setTriggerDelay(triggerDelayMs);
        cfg.setCooldownEnabled(cooldownEnabled);
        return cfg;
    }

    private static Hero createHero(long heroGuid, long playerGuid) {
        Hero hero = new Hero(heroGuid, playerGuid, 13001, "HeroCooldown", "P1", GameObjectCamp.CAMP_1, 1000, 100);
        hero.initialize();
        hero.setVisible(true);
        hero.setActive(true);
        hero.setCurrentMana(100);
        return hero;
    }
}
