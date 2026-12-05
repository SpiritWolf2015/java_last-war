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

@DisplayName("BattleRobotAiTickSystem tick 编排拆分回归")
class BattleRobotAiTickSystemTickTest {

    @Test
    @DisplayName("tick 应委托 robot AI phase")
    void tickShouldDelegateRobotAiPhase() {
        RecordingBattleRobotAiTickSystem system = new RecordingBattleRobotAiTickSystem(false);

        system.tick(1000L);

        assertEquals(List.of("robot:1000"), system.getCalls());
    }

    @Test
    @DisplayName("tick 应隔离 robot AI 阶段异常")
    void tickShouldIsolateRobotAiStageFailure() {
        RecordingBattleRobotAiTickSystem system = new RecordingBattleRobotAiTickSystem(true);

        assertDoesNotThrow(() -> system.tick(1000L));
        assertEquals(List.of("robot:1000"), system.getCalls());
    }

    private static final class RecordingBattleRobotAiTickSystem extends BattleRobotAiTickSystem {
        private final List<String> calls = new ArrayList<>();

        private final boolean failRobotAiStage;

        private RecordingBattleRobotAiTickSystem(boolean failRobotAiStage) {
            super(TestBundles.from(new TestCapabilitySource(BattleSessions.create(8812L, "robot-ai-tick-test"))), null);
            this.failRobotAiStage = failRobotAiStage;
        }

        @Override
        protected void processRobotAiTick(long nowMillis) {
            calls.add("robot:" + nowMillis);
            if (failRobotAiStage) {
                throw new IllegalStateException("robot ai stage failed");
            }
        }

        private List<String> getCalls() {
            return calls;
        }
    }
}
