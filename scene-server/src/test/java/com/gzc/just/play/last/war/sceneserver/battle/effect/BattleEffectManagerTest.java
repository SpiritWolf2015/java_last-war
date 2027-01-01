package com.gzc.just.play.last.war.sceneserver.battle.effect;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Collections;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;

@DisplayName("战斗效果调度器测试")
class BattleEffectManagerTest {

    private static final class TestEffect extends SkillEffect {
        private int beginCount;

        private int updateCount;

        private long beginStartTime;

        private TestEffect(EffectConfig config, long startTime) {
            super(config, null, Collections.emptyList(), startTime);
        }

        @Override
        protected void onBegin() {
            beginCount++;
            beginStartTime = startTime;
        }

        @Override
        protected boolean onUpdate(long currentTime, int tickSpan) {
            updateCount++;
            // 第二次 update 结束，便于测试“触发后会进入 active 并持续至少一帧”。
            return updateCount >= 2;
        }

        @Override
        protected void onEnd() {
            // no-op
        }
    }

    @Test
    @DisplayName("延迟效果：未到点进入waiting，到点后begin并进入active")
    void delayedEffectWaitingAndActivation() {
        BattleEffectManager mgr = new BattleEffectManager(null);

        EffectConfig cfg = new EffectConfig(1001, "DelayTest", EffectType.DAMAGE,
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService());
        cfg.setTriggerDelay(500);

        long t0 = 1000;
        TestEffect e = new TestEffect(cfg, t0);

        mgr.addEffect(e, t0);
        assertEquals(1, mgr.getWaitingEffectCount());
        assertEquals(0, mgr.getActiveEffectCount());
        assertEquals(0, e.beginCount);

        // 未到点：仍在 waiting
        mgr.tick(1200, 200);
        assertEquals(1, mgr.getWaitingEffectCount());
        assertEquals(0, mgr.getActiveEffectCount());
        assertEquals(0, e.beginCount);

        // 到点：搬运到 active，并在同一帧 update 一次
        mgr.tick(1500, 300);
        assertEquals(0, mgr.getWaitingEffectCount());
        assertEquals(1, mgr.getActiveEffectCount());
        assertEquals(1, e.beginCount);
        assertEquals(1, e.updateCount);

        // 下一帧：第二次 update 后结束
        mgr.tick(1600, 100);
        assertEquals(0, mgr.getWaitingEffectCount());
        assertEquals(0, mgr.getActiveEffectCount());
        assertEquals(2, e.updateCount);
    }

    @Test
    @DisplayName("延迟效果：触发时以实际tick时间作为startTime起点")
    void delayedEffectStartTimeUsesActualTickTime() {
        BattleEffectManager mgr = new BattleEffectManager(null);

        EffectConfig cfg = new EffectConfig(1002, "DelayStartTime", EffectType.HEAL,
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService());
        cfg.setTriggerDelay(500);

        long t0 = 1000;
        TestEffect e = new TestEffect(cfg, t0);
        mgr.addEffect(e, t0);

        // 跳过到 1550（比 triggerAt=1500 晚 50ms）
        mgr.tick(1550, 550);

        assertEquals(1, e.beginCount);
        assertEquals(1550, e.beginStartTime);
    }
}
