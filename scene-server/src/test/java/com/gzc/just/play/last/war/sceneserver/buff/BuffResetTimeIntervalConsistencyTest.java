package com.gzc.just.play.last.war.sceneserver.buff;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.config.DebuffType;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.config.ReplaceType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.UnitCapabilityProviderAccess;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;

@DisplayName("Buff ResetTime 不重置 interval 计时（对齐 C++）")
class BuffResetTimeIntervalConsistencyTest {

    private final UnitCapabilityProviderAccess provider = QuerySupport.provider();

    static class TestGameUnit extends GameUnit {
        public TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
            int maxHealth, int maxMana, double attack, double defense, double speed) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed);
        }

    }

    private TestGameUnit target;

    @BeforeEach
    void setUp() {
        target = new TestGameUnit(3001L, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 0, 10);
        QuerySupport.unitQuery().getCombatAccess(target).initialize(target);
        target.setVisible(true);
        target.setActive(true);
    }

    private static EffectConfig newDotDebuffCfg(int effectId, int durationMs, int intervalMs) {
        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(effectId);
        cfg.setEffectName("dot#" + effectId);
        cfg.setEffectType(EffectType.DEBUFF);
        cfg.setDuration(durationMs);
        cfg.setIntervalTime(intervalMs);
        cfg.setDebuffType(DebuffType.POISON);
        cfg.setBaseValue(1);

        // 同 buff 重复施加：ResetTime
        cfg.setReplaceType(ReplaceType.RESET);
        cfg.setReplaceTimes(3);
        return cfg;
    }

    @Test
    @DisplayName("ResetTime 只刷新持续时间，不应重置 interval 基准")
    void resetShouldNotRestartIntervalSchedule() {
        EffectConfig cfg = newDotDebuffCfg(6001, 5000, 1000);

        long t0 = 1000;
        assertTrue(provider.getBuffManager(target).addBuff(cfg, target, t0));

        BuffInstance inst = provider.getBuffManager(target).getAllBuffs().iterator().next();
        assertEquals(t0 - 1000, inst.getLastTickTime(), "对齐 C++：首次 interval 应尽快触发");

        // 第一次心跳：应立即触发一次 interval，使 lastTickTime 变为 t0
        provider.getBuffManager(target).heartBeat(t0, 50);
        assertEquals(t0, inst.getLastTickTime());

        // 重复施加同 buff（Reset）：刷新持续时间，但不应改 lastTickTime
        long t1 = 1500;
        assertTrue(provider.getBuffManager(target).addBuff(cfg, target, t1));
        assertEquals(t0, inst.getLastTickTime(), "对齐 C++ ResetTime：不重置 interval 计时");

        // 若 interval 未被重置，则在 t0+1000 时应再次触发
        long t2 = 2000;
        provider.getBuffManager(target).heartBeat(t2, 50);
        assertEquals(t2, inst.getLastTickTime(), "t0+interval 时应触发下一次 interval");
    }

    @Test
    @DisplayName("大步长心跳后 interval 基准应按固定步长推进，而不是直接跳到当前时刻")
    void largeTickShouldAdvanceIntervalBaselineByFixedStep() {
        EffectConfig cfg = newDotDebuffCfg(6002, 8000, 1000);

        long t0 = 1000;
        assertTrue(provider.getBuffManager(target).addBuff(cfg, target, t0));

        BuffInstance inst = provider.getBuffManager(target).getAllBuffs().iterator().next();
        assertEquals(0, inst.getLastTickTime(), "构造后应按 startTime-interval 建立首跳基准");

        // 一次大步长心跳跨过多个 interval：对齐 C++，本拍只结算一次，但 lastTickTime 只前进一个 interval。
        provider.getBuffManager(target).heartBeat(2500, 1500);
        assertEquals(1000, inst.getLastTickTime(),
            "大步长 tick 后应只推进一个固定 interval，保留后续逐拍追平 backlog 的能力");

        // 下一拍仍应继续追平 backlog，而不是因为 lastTickTime 被直接设为 now 而跳过。
        provider.getBuffManager(target).heartBeat(2600, 100);
        assertEquals(2000, inst.getLastTickTime(),
            "下一拍应继续按固定 interval 追平 backlog，而不是整体向后漂移");
    }

}
