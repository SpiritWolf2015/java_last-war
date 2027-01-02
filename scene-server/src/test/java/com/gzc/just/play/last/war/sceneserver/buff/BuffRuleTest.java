package com.gzc.just.play.last.war.sceneserver.buff;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.config.BuffType;
import com.gzc.just.play.last.war.sceneserver.config.DebuffType;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.config.ReplaceType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.UnitCapabilityProviderAccess;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;

@DisplayName("Buff 互斥/覆盖/堆叠规则测试")
class BuffRuleTest {

    private final UnitCapabilityProviderAccess provider = QuerySupport.provider();

    static class TestGameUnit extends GameUnit {
        public TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
            int maxHealth, int maxMana, double attack, double defense, double speed) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed);
        }

    }

    static class HeroLikeTestGameUnit extends TestGameUnit {
        public HeroLikeTestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
            int maxHealth, int maxMana, double attack, double defense, double speed) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed);
        }

        public boolean isHero() {
            return true;
        }
    }

    private TestGameUnit target;

    @BeforeEach
    void setUp() {
        target = new TestGameUnit(2001L, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(target).initialize(target);
        target.setVisible(true);
        target.setActive(true);
    }

    private static EffectConfig newBuffCfg(int effectId, int durationMs) {
        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(effectId);
        cfg.setEffectName("buff#" + effectId);
        cfg.setEffectType(EffectType.BUFF);
        cfg.setDuration(durationMs);
        cfg.setBuffType(BuffType.ATTACK_BOOST);
        cfg.setBaseValue(1);
        return cfg;
    }

    private static EffectConfig newControlCfg(int effectId, int durationMs, DebuffType debuffType) {
        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(effectId);
        cfg.setEffectName("control#" + effectId);
        cfg.setEffectType(EffectType.CONTROL);
        cfg.setDuration(durationMs);
        cfg.setDebuffType(debuffType);
        return cfg;
    }

    @Test
    @DisplayName("RejectId：互斥组相同则新 buff 失效")
    void rejectIdShouldRejectNewBuff() {
        EffectConfig b1 = newBuffCfg(5001, 1000);
        b1.setRejectId(10);

        EffectConfig b2 = newBuffCfg(5002, 1000);
        b2.setRejectId(10);

        assertTrue(provider.getBuffManager(target).addBuff(b1, target, 1000));
        assertFalse(provider.getBuffManager(target).addBuff(b2, target, 1000));

        assertEquals(1, provider.getBuffManager(target).getTotalBuffCount());
    }

    @Test
    @DisplayName("ReplaceId：覆盖组相同则旧 buff SetExpired，新 buff 生效（下一次心跳移除旧 buff）")
    void replaceIdShouldExpireOldAndAddNew() {
        EffectConfig oldBuff = newBuffCfg(5001, 1000);
        oldBuff.setReplaceId(20);

        EffectConfig newBuff = newBuffCfg(5002, 1000);
        newBuff.setReplaceId(20);

        assertTrue(provider.getBuffManager(target).addBuff(oldBuff, target, 1000));
        assertTrue(provider.getBuffManager(target).addBuff(newBuff, target, 1000));

        // 对齐 C++：旧 buff 不会在 addBuff 中立刻移除，而是 SetExpired 后在下一次 update 结束
        provider.getBuffManager(target).heartBeat(1000, 50);

        List<BuffInstance> all = new java.util.ArrayList<>(provider.getBuffManager(target).getAllBuffs());
        assertEquals(1, all.size());
        assertEquals(5002, all.get(0).getEffectConfig().getEffectId());

    }

    @Test
    @DisplayName("ReplaceId：连续覆盖在心跳后只保留最新实例")
    void replaceIdShouldKeepLatestAfterHeartbeat() {
        int replaceId = 30;

        EffectConfig old1 = newBuffCfg(5101, 10_000);
        old1.setReplaceId(replaceId);

        EffectConfig old2 = newBuffCfg(5102, 10_000);
        old2.setReplaceId(replaceId);

        EffectConfig newer = newBuffCfg(5103, 10_000);
        newer.setReplaceId(replaceId);

        long t0 = 1000;
        long t1 = 1200;
        assertTrue(provider.getBuffManager(target).addBuff(old1, target, t0));
        assertTrue(provider.getBuffManager(target).addBuff(old2, target, t1));
        assertTrue(provider.getBuffManager(target).addBuff(newer, target, t1));

        // addBuff 里只做 SetExpired，不会立刻移除旧 buff
        assertEquals(3, provider.getBuffManager(target).getTotalBuffCount());

        // 下一次心跳：已过期实例统一结束，仅保留最新实例
        provider.getBuffManager(target).heartBeat(t1, 50);

        List<BuffInstance> all = new java.util.ArrayList<>(provider.getBuffManager(target).getAllBuffs());
        assertEquals(1, all.size());
        assertEquals(5103, all.get(0).getEffectConfig().getEffectId());
    }

    @Test
    @DisplayName("ReplaceType_FORBID：同 Buff 不可堆叠，新 buff 失效")
    void forbidShouldRejectSameBuff() {
        EffectConfig cfg = newBuffCfg(5003, 1000);
        cfg.setReplaceType(ReplaceType.FORBID);

        assertTrue(provider.getBuffManager(target).addBuff(cfg, target, 1000));
        assertFalse(provider.getBuffManager(target).addBuff(cfg, target, 1200));

        assertEquals(1, provider.getBuffManager(target).getTotalBuffCount());
    }

    @Test
    @DisplayName("ReplaceType_RESET：同 Buff 旧实例加层并刷新时间，新 buff 失效")
    void resetShouldIncreaseStacksAndRefreshDuration() {
        EffectConfig cfg = newBuffCfg(5004, 1000);
        cfg.setReplaceType(ReplaceType.RESET);
        cfg.setReplaceTimes(3);
        cfg.setStackable(true);
        cfg.setMaxStacks(3);

        long t0 = 1000;
        assertTrue(provider.getBuffManager(target).addBuff(cfg, target, t0));

        // 第二次添加：应当刷新旧 buff 的持续时间，且层数 +1
        long t1 = 1500;
        assertTrue(provider.getBuffManager(target).addBuff(cfg, target, t1));

        assertEquals(1, provider.getBuffManager(target).getTotalBuffCount());
        BuffInstance only = provider.getBuffManager(target).getAllBuffs().iterator().next();
        assertEquals(2, only.getCurrentStacks());

        // 刷新后：剩余时间应接近 duration（这里直接验证：在 t1 时刻剩余应为 1000ms）
        assertEquals(1000, only.getRemainingTime(t1));
    }

    @Test
    @DisplayName("ReplaceType_SINGLE_CALCULATE：同 Buff 允许并存，但超过次数上限则新 buff 失效")
    void singleCalculateShouldAllowMultipleUntilLimit() {
        EffectConfig cfg = newBuffCfg(5005, 1000);
        cfg.setReplaceType(ReplaceType.SINGLE_CALCULATE);
        cfg.setReplaceTimes(2);

        assertTrue(provider.getBuffManager(target).addBuff(cfg, target, 1000));
        assertTrue(provider.getBuffManager(target).addBuff(cfg, target, 1100));
        assertFalse(provider.getBuffManager(target).addBuff(cfg, target, 1200));

        assertEquals(2, provider.getBuffManager(target).getTotalBuffCount());
    }

    @Test
    @DisplayName("CONTROL：应按 Debuff 处理并应用控制状态")
    void controlEffectShouldApplyAsDebuff() {
        TestGameUnit caster =
            new TestGameUnit(2002L, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(caster).initialize(caster);
        caster.setVisible(true);
        caster.setActive(true);

        EffectConfig ctrl = newControlCfg(6001, 1000, DebuffType.STUN);

        long now = System.currentTimeMillis();
        assertTrue(provider.getBuffManager(target).addBuff(ctrl, caster, now));
        assertTrue(target.isStunned(), "CONTROL(STUN) 应使目标进入眩晕状态");

        // 不在单测中 sleep，直接移除 buff 验证卸载对称性。
        BuffInstance only = provider.getBuffManager(target).getAllBuffs().iterator().next();
        assertTrue(provider.getBuffManager(target).removeBuff(only.getBuffId(), now));
        assertFalse(target.isStunned(), "控制 debuff 被移除后应解除");
    }

    @Test
    @DisplayName("非英雄施法者死亡：下一次心跳应移除其 Buff")
    void deadNonHeroCasterShouldExpireBuffOnHeartbeat() {
        TestGameUnit caster =
            new TestGameUnit(2003L, GameObjectType.MONSTER, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(caster).initialize(caster);
        caster.setVisible(true);
        caster.setActive(true);

        EffectConfig cfg = newBuffCfg(7001, 5000);
        assertTrue(provider.getBuffManager(target).addBuff(cfg, caster, 1000));
        assertEquals(1, provider.getBuffManager(target).getTotalBuffCount());

        caster.setDead(true);
        provider.getBuffManager(target).heartBeat(1100, 50);

        assertEquals(0, provider.getBuffManager(target).getTotalBuffCount());
    }

    @Test
    @DisplayName("英雄施法者死亡：Buff 不应按 NPC 口径提前移除")
    void deadHeroCasterShouldNotExpireBuffOnHeartbeat() {
        HeroLikeTestGameUnit caster =
            new HeroLikeTestGameUnit(2004L, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(caster).initialize(caster);
        caster.setVisible(true);
        caster.setActive(true);

        EffectConfig cfg = newBuffCfg(7002, 5000);
        assertTrue(provider.getBuffManager(target).addBuff(cfg, caster, 1000));

        caster.setDead(true);
        provider.getBuffManager(target).heartBeat(1100, 50);

        assertEquals(1, provider.getBuffManager(target).getTotalBuffCount());
    }

    @Test
    @DisplayName("clearAtDie=true：目标死亡后应移除 Buff")
    void clearAtDieTrueShouldExpireBuffWhenTargetDies() {
        HeroLikeTestGameUnit caster =
            new HeroLikeTestGameUnit(2005L, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(caster).initialize(caster);
        caster.setVisible(true);
        caster.setActive(true);

        EffectConfig cfg = newBuffCfg(7003, 5000);
        cfg.setClearAtDie(true);

        assertTrue(provider.getBuffManager(target).addBuff(cfg, caster, 1000));
        target.setDead(true);
        provider.getBuffManager(target).heartBeat(1100, 50);

        assertEquals(0, provider.getBuffManager(target).getTotalBuffCount());
    }

    @Test
    @DisplayName("clearAtDie=false：目标死亡后 Buff 仍保留")
    void clearAtDieFalseShouldKeepBuffWhenTargetDies() {
        HeroLikeTestGameUnit caster =
            new HeroLikeTestGameUnit(2006L, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(caster).initialize(caster);
        caster.setVisible(true);
        caster.setActive(true);

        EffectConfig cfg = newBuffCfg(7004, 5000);
        cfg.setClearAtDie(false);

        assertTrue(provider.getBuffManager(target).addBuff(cfg, caster, 1000));
        target.setDead(true);
        provider.getBuffManager(target).heartBeat(1100, 50);

        assertEquals(1, provider.getBuffManager(target).getTotalBuffCount());
    }

}
