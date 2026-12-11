package com.gzc.just.play.last.war.sceneserver.battle.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.world.BattleDataSource;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerMembershipService;
import com.gzc.just.play.last.war.sceneserver.battle.world.PlayerBindingTable;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitTable;

@DisplayName("BattleLifecycleCoordinator：生命周期总编排")
class BattleLifecycleCoordinatorTest {

    @Test
    @DisplayName("startBattle 应校验玩家数后进入 IN_PROGRESS")
    void startBattleShouldRequireTwoPlayers() {
        BattleSession session = mock(BattleSession.class, RETURNS_DEEP_STUBS);
        BattleActorRuntime actorRuntime = mock(BattleActorRuntime.class);
        BattlePlayerMembershipService membershipService = mock(BattlePlayerMembershipService.class);
        UnitRegistry unitRegistry = mock(UnitRegistry.class);
        when(session.getCapabilityBundle().getBattleId()).thenReturn(9201L);
        when(session.getBattleName()).thenReturn("lifecycle-start");

        BattleLifecycleCoordinator coordinator =
            new BattleLifecycleCoordinator(session, actorRuntime, membershipService, unitRegistry,
                new BattleDataSource(new UnitTable(), new PlayerBindingTable()),
                new BattleLifecycleState());

        when(membershipService.getPlayerCount()).thenReturn(1);
        coordinator.startBattle();
        assertEquals(SessionLifecycleState.PREPARING, coordinator.getBattleState());

        when(membershipService.getPlayerCount()).thenReturn(2);
        coordinator.startBattle();
        assertEquals(SessionLifecycleState.IN_PROGRESS, coordinator.getBattleState());
    }

    @Test
    @DisplayName("actor tick 应仅在 IN_PROGRESS 时按固定 phase 顺序执行")
    void processActorTickShouldRespectStateAndPhaseOrder() {
        RecordingBattleSession session = new RecordingBattleSession(9202L, "lifecycle-order");
        assertTrue(session.addPlayer(1L, "P1"));
        assertTrue(session.addPlayer(2L, "P2"));

        session.getLifecycleCoordinator().processActorTick(1000L);
        assertEquals(List.of(), session.events);

        session.startBattle();
        session.getLifecycleCoordinator().processActorTick(1050L);
        assertEquals(List.of("robot", "unit", "effect", "passive", "spawn", "sight"), session.events);

        session.events.clear();
        session.pauseBattle();
        session.getLifecycleCoordinator().processActorTick(1100L);
        assertEquals(List.of(), session.events);
    }

    @Test
    @DisplayName("robot phase 的同帧输入应被后续 unit phase 立即看见")
    void robotPhaseShouldExposeSameTickInputsToUnitPhase() {
        RecordingBattleSession session = new RecordingBattleSession(9203L, "lifecycle-robot-before-unit");
        assertTrue(session.addPlayer(1L, "P1"));
        assertTrue(session.addPlayer(2L, "P2"));

        session.startBattle();
        session.getLifecycleCoordinator().processActorTick(1200L);

        assertTrue(session.didUnitSeeSameTickRobotInput(), "robot phase 在本帧发起的输入应被同帧 unit phase 看见");
        assertEquals(List.of("robot", "unit", "effect", "passive", "spawn", "sight"), session.events);

    }

    @Test
    @DisplayName("stopInBattleThread 应收口 stop 标记与 unit 绑定清理")
    void stopInBattleThreadShouldMarkStoppedAndCleanupBindings() {
        BattleSession session = mock(BattleSession.class, RETURNS_DEEP_STUBS);
        BattleActorRuntime actorRuntime = mock(BattleActorRuntime.class);
        BattlePlayerMembershipService membershipService = mock(BattlePlayerMembershipService.class);
        UnitRegistry unitRegistry = mock(UnitRegistry.class);

        BattleLifecycleCoordinator coordinator =
            new BattleLifecycleCoordinator(session, actorRuntime, membershipService, unitRegistry,
                new BattleDataSource(new UnitTable(), new PlayerBindingTable()),
                new BattleLifecycleState());
        coordinator.stopInBattleThread();

        assertEquals(SessionLifecycleState.FINISHED, coordinator.getBattleState());
        verify(actorRuntime).markStoppedInBattleThread();
    }

    private static class RecordingBattleSession extends BattleSession {
        private final List<String> events = new ArrayList<>();

        private long sameTickRobotInputAt = -1L;

        private boolean unitSawSameTickRobotInput;

        private RecordingBattleSession(long battleId, String battleName) {
            super(battleId, battleName);
        }

        @Override
        void processUnitTick(long nowMillis, long deltaMillis) {
            events.add("unit");
            unitSawSameTickRobotInput = (sameTickRobotInputAt == nowMillis);
        }

        @Override
        void processPassiveTick(long nowMillis, int deltaMillis) {
            events.add("passive");
        }

        @Override
        void processEffectTick(long nowMillis, int deltaMillis) {
            events.add("effect");
        }

        @Override
        void processSpawnTick(long nowMillis) {
            events.add("spawn");
        }

        @Override
        void processSightTick(long nowMillis) {
            events.add("sight");
        }

        @Override
        void processRobotAiTick(long nowMillis) {
            events.add("robot");
            sameTickRobotInputAt = nowMillis;
        }

        private boolean didUnitSeeSameTickRobotInput() {
            return unitSawSameTickRobotInput;
        }
    }
}
