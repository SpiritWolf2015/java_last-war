package com.gzc.just.play.last.war.sceneserver.buff;

import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Buff ResetTime 不重置 interval 计时（对齐 C++）")
class BuffResetTimeIntervalConsistencyTest {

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

    private TestGameUnit target;

    @BeforeEach
    void setUp() {
        target = new TestGameUnit(3001L, GameObjectType.HERO, GameObjectCamp.BLUE, 1000, 200, 10, 0, 10);
        target.initialize();
        target.setVisible(true);
        target.setActive(true);
    }

    private static EffectConfig newDotDebuffCfg(int effectId, int durationMs, int intervalMs) {
        EffectConfig cfg = new EffectConfig();
        cfg.setEffectId(effectId);
        cfg.setEffectName("dot#" + effectId);
        cfg.setEffectType(EffectConfig.EffectType.DEBUFF);
        cfg.setDuration(durationMs);
        cfg.setIntervalTime(intervalMs);
        cfg.setDebuffType(EffectConfig.DebuffType.POISON);
        cfg.setBaseValue(1);

        // 同 buff 重复施加：ResetTime
        cfg.setReplaceType(EffectConfig.ReplaceType.RESET);
        cfg.setReplaceTimes(3);
        return cfg;
    }

    @Test
    @DisplayName("ResetTime 只刷新持续时间，不应重置 interval 基准")
    void resetShouldNotRestartIntervalSchedule() {
        EffectConfig cfg = newDotDebuffCfg(6001, 5000, 1000);

        long t0 = 1000;
        assertTrue(target.getBuffManager().addBuff(cfg, target, t0));

        BuffInstance inst = target.getBuffManager().getAllBuffs().iterator().next();
        assertEquals(t0 - 1000, inst.getLastTickTime(), "对齐 C++：首次 interval 应尽快触发");

        // 第一次心跳：应立即触发一次 interval，使 lastTickTime 变为 t0
        target.getBuffManager().heartBeat(t0, 50);
        assertEquals(t0, inst.getLastTickTime());

        // 重复施加同 buff（Reset）：刷新持续时间，但不应改 lastTickTime
        long t1 = 1500;
        assertTrue(target.getBuffManager().addBuff(cfg, target, t1));
        assertEquals(t0, inst.getLastTickTime(), "对齐 C++ ResetTime：不重置 interval 计时");

        // 若 interval 未被重置，则在 t0+1000 时应再次触发
        long t2 = 2000;
        target.getBuffManager().heartBeat(t2, 50);
        assertEquals(t2, inst.getLastTickTime(), "t0+interval 时应触发下一次 interval");
    }
}
