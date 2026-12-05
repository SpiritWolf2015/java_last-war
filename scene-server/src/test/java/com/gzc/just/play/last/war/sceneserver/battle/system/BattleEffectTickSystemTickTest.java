package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.world.TestBundles;
import com.gzc.just.play.last.war.sceneserver.battle.world.TestCapabilitySource;

@DisplayName("BattleEffectTickSystem tick 编排拆分回归")
class BattleEffectTickSystemTickTest {

    @Test
    @DisplayName("tick 应委托 effect phase 并透传时间参数")
    void tickShouldDelegateEffectPhaseWithTickArgs() {
        RecordingBattleEffectTickSystem system = new RecordingBattleEffectTickSystem(false);

        system.tick(1000L, 50);

        assertEquals(List.of("effect:1000:50"), system.getCalls());
    }

    @Test
    @DisplayName("tick 应隔离 effect 阶段异常")
    void tickShouldIsolateEffectStageFailure() {
        RecordingBattleEffectTickSystem system = new RecordingBattleEffectTickSystem(true);

        assertDoesNotThrow(() -> system.tick(1000L, 50));
        assertEquals(List.of("effect:1000:50"), system.getCalls());
    }

    private static final class RecordingBattleEffectTickSystem extends BattleEffectTickSystem {
        private final List<String> calls = new ArrayList<>();

        private final boolean failEffectStage;

        private RecordingBattleEffectTickSystem(boolean failEffectStage) {
            super(TestBundles.from(new TestCapabilitySource(BattleSessions.create(8810L, "effect-tick-test"))), null);
            this.failEffectStage = failEffectStage;
        }

        @Override
        protected void processEffectTick(long nowMillis, int deltaMillis) {
            calls.add("effect:" + nowMillis + ":" + deltaMillis);
            if (failEffectStage) {
                throw new IllegalStateException("effect stage failed");
            }
        }

        private List<String> getCalls() {
            return calls;
        }
    }
}
