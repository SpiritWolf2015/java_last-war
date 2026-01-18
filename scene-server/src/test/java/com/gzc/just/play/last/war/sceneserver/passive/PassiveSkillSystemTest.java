package com.gzc.just.play.last.war.sceneserver.passive;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectConfig;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("被动技能系统测试")
class PassiveSkillSystemTest {

    static class TestGameUnit extends GameUnit {
        public TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
                            int maxHealth, int maxMana, double attack, double defense, double speed) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed);
        }

        @Override
        protected void checkDeadState() {
            // 测试实现
        }
    }

    private BattleSession session;
    private PassiveSkillManager pm;
    private PassiveSkillConfigManager cfgMgr;

    private TestGameUnit owner;
    private TestGameUnit target;

    @BeforeEach
    void setUp() {
        session = new BattleSession(1L, "test");
        pm = session.getPassiveSkillManager();
        cfgMgr = PassiveSkillConfigManager.getInstance();
        cfgMgr.clearAll();

        owner = new TestGameUnit(1001L, GameObjectType.HERO, GameObjectCamp.RED, 1000, 200, 100, 50, 100);
        target = new TestGameUnit(2001L, GameObjectType.HERO, GameObjectCamp.BLUE, 800, 150, 80, 40, 80);
        owner.initialize();
        target.initialize();
    }

    @Test
    @DisplayName("BloodSeek：按 para1 千分比吸血")
    void bloodSeekShouldHealOwnerByDamagePercent() {
        int passiveId = 9001;

        PassiveEffectConfig pe = new PassiveEffectConfig();
        pe.setEffectId(1);
        pe.setType(PassiveEffectType.BLOOD_SEEK);
        pe.setBase(0);
        pe.setPercentPermille(100); // 10%
        pe.setTargetMaxHpPercentPermille(0);
        pe.setSelfMaxHpPercentPermille(0);

        PassiveSkillConfig cfg = new PassiveSkillConfig();
        cfg.setPassiveSkillId(passiveId);
        cfg.addTriggerType(PassiveSkillTriggerType.SKILL_HURT);
        cfg.setTriggerRatePermille(1000);
        cfg.setCooldownMs(0);
        cfg.addPassiveEffect(pe);
        cfgMgr.register(cfg);

        long now = 1000;
        pm.addPassiveSkill(owner, passiveId, now);

        owner.takeFinalDamage(500, target);
        int before = owner.getCurrentHealth();

        pm.trigger(owner, PassiveSkillTriggerType.SKILL_HURT, target, 500, 0, 0, now);

        assertEquals(before + 50, owner.getCurrentHealth());
    }

    @Test
    @DisplayName("Rebound：按 para1 千分比反弹伤害给触发目标")
    void reboundShouldDamageTriggerTarget() {
        int passiveId = 9002;

        PassiveEffectConfig pe = new PassiveEffectConfig();
        pe.setEffectId(1);
        pe.setType(PassiveEffectType.REBOUND);
        pe.setBase(0);
        pe.setPercentPermille(1000); // 100%
        pe.setTargetMaxHpPercentPermille(0);
        pe.setSelfMaxHpPercentPermille(0);

        PassiveSkillConfig cfg = new PassiveSkillConfig();
        cfg.setPassiveSkillId(passiveId);
        cfg.addTriggerType(PassiveSkillTriggerType.HURTED);
        cfg.setTriggerRatePermille(1000);
        cfg.addPassiveEffect(pe);
        cfgMgr.register(cfg);

        long now = 1000;
        pm.addPassiveSkill(owner, passiveId, now);

        int before = target.getCurrentHealth();
        pm.trigger(owner, PassiveSkillTriggerType.HURTED, target, 120, 0, 0, now);

        assertTrue(target.getCurrentHealth() < before);
        assertEquals(before - 120, target.getCurrentHealth());
    }

    @Test
    @DisplayName("Relive：死亡后等待一段时间复活到 base+percent*Max")
    void reliveShouldReviveAfterDelayToConfiguredHpMp() {
        int passiveId = 9003;

        PassiveEffectConfig pe = new PassiveEffectConfig();
        pe.setEffectId(1);
        pe.setType(PassiveEffectType.RELIVE);
        pe.setWaitMillis(200);
        pe.setHpBase(100);
        pe.setHpPercentPermille(500); // 50%
        pe.setMpBase(0);
        pe.setMpPercentPermille(500); // 50%

        PassiveSkillConfig cfg = new PassiveSkillConfig();
        cfg.setPassiveSkillId(passiveId);
        cfg.addTriggerType(PassiveSkillTriggerType.DIE);
        cfg.setTriggerRatePermille(1000);
        cfg.setEffectWhenDead(true); // 死亡后仍允许触发
        cfg.addPassiveEffect(pe);
        cfgMgr.register(cfg);

        long now = 1000;
        pm.addPassiveSkill(owner, passiveId, now);

        // 击杀 owner
        owner.takeFinalDamage(2000, target);
        assertTrue(owner.isDead());

        pm.trigger(owner, PassiveSkillTriggerType.DIE, target, 0, 0, 0, now);
        assertTrue(owner.isReliving());

        // 未到点：不复活
        pm.tick(now + 199, 199);
        assertTrue(owner.isDead());

        // 到点：复活
        pm.tick(now + 200, 1);
        assertFalse(owner.isDead());
        assertEquals(600, owner.getCurrentHealth()); // 100 + 50%*1000
        assertEquals(100, owner.getCurrentMana());   // 0 + 50%*200
    }
}
