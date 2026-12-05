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

@DisplayName("BattleSightTickSystem tick 编排拆分回归")
class BattleSightTickSystemTickTest {

    @Test
    @DisplayName("tick 应委托 sight phase")
    void tickShouldDelegateSightPhase() {
        RecordingBattleSightTickSystem system = new RecordingBattleSightTickSystem(false);

        system.tick(1000L);

        assertEquals(List.of("sight:1000"), system.getCalls());
    }

    @Test
    @DisplayName("tick 应隔离 sight 阶段异常")
    void tickShouldIsolateSightStageFailure() {
        RecordingBattleSightTickSystem system = new RecordingBattleSightTickSystem(true);

        assertDoesNotThrow(() -> system.tick(1000L));
        assertEquals(List.of("sight:1000"), system.getCalls());
    }

    private static final class RecordingBattleSightTickSystem extends BattleSightTickSystem {
        private final List<String> calls = new ArrayList<>();

        private final boolean failSightStage;

        private RecordingBattleSightTickSystem(boolean failSightStage) {
            super(TestBundles.from(new TestCapabilitySource(BattleSessions.create(8811L, "sight-tick-test"))), null,
                null, null);
            this.failSightStage = failSightStage;
        }

        @Override
        protected void processSightTick(long nowMillis) {
            calls.add("sight:" + nowMillis);
            if (failSightStage) {
                throw new IllegalStateException("sight stage failed");
            }
        }

        private List<String> getCalls() {
            return calls;
        }
    }
}
