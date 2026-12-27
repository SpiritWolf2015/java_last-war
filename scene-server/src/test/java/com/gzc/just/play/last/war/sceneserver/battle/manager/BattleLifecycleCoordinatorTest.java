package com.gzc.just.play.last.war.sceneserver.battle.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import com.gzc.just.play.last.war.sceneserver.battle.model.BattleRuntimeState;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleEffectTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattlePassiveTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleReconnectSnapshotService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleRobotAiTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSightRegistrationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSightTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSpawnSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleDataSource;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerMembershipService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleRuntimeStateDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.PlayerBindingTable;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitTable;

@DisplayName("BattleLifecycleCoordinator：生命周期总编排")
class BattleLifecycleCoordinatorTest {

    /** 构造带 spy dispatcher 的编排入口，phase 顺序由 InOrder 校验。 */
    private static BattleTickDispatcher recordingDispatcher() {
        return spy(new BattleTickDispatcher(
            mock(BattleRobotAiTickSystem.class),
            mock(BattleUnitTickSystem.class),
            mock(BattleEffectTickSystem.class),
            mock(BattlePassiveTickSystem.class),
            mock(BattleSpawnSystem.class),
            mock(BattleSightTickSystem.class),
            mock(BattleReconnectSnapshotService.class)));
    }

    private static BattleLifecycleCoordinator coordinator(BattleTickDispatcher dispatcher,
        BattleActorRuntime actorRuntime, BattlePlayerMembershipService membershipService,
        UnitRegistry unitRegistry, BattleLifecycleState state) {
        return bind(new BattleLifecycleCoordinator(actorRuntime, membershipService,
            unitRegistry, new BattleDataSource(new UnitTable(), new PlayerBindingTable()), state,
            mock(BattleReconnectSnapshotService.class), mock(BattleSightRegistrationService.class)),
            dispatcher, new DefaultSpecializedLifecycle());
    }

    private static BattleLifecycleCoordinator bind(BattleLifecycleCoordinator result,
        BattleTickDispatcher dispatcher, BattleSpecializedLifecycle specializedLifecycle) {
        result.bindDependencies(dispatcher, specializedLifecycle,
            new BattleRuntimeStateDao(new BattleRuntimeState()),
            mock(BattleIdentityAccess.class), new BattleThreadContext(9200L, "lifecycle-test"));
        return result;
    }

    @Test
    @DisplayName("startBattle 应校验玩家数后进入 IN_PROGRESS")
    void startBattleShouldRequireTwoPlayers() {
        BattleActorRuntime actorRuntime = mock(BattleActorRuntime.class);
        BattlePlayerMembershipService membershipService = mock(BattlePlayerMembershipService.class);
        UnitRegistry unitRegistry = mock(UnitRegistry.class);
        BattleLifecycleCoordinator coordinator = coordinator(
            mock(BattleTickDispatcher.class), actorRuntime, membershipService, unitRegistry,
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
        BattlePlayerMembershipService membershipService = mock(BattlePlayerMembershipService.class);
        BattleTickDispatcher dispatcher = recordingDispatcher();
        BattleLifecycleCoordinator coordinator = coordinator(dispatcher,
            mock(BattleActorRuntime.class), membershipService, mock(UnitRegistry.class),
            new BattleLifecycleState());

        // PREPARING 态不驱动 phase
        coordinator.processActorTick(1000L);
        verify(dispatcher, never()).dispatchAllPhaseTicks(anyLong(), anyLong());

        when(membershipService.getPlayerCount()).thenReturn(2);
        coordinator.startBattle();
        coordinator.processActorTick(1050L);

        InOrder order = inOrder(dispatcher);
        order.verify(dispatcher).dispatchRobotAiTick(1050L);
        order.verify(dispatcher).dispatchUnitTick(eq(1050L), anyLong());
        order.verify(dispatcher).dispatchEffectTick(eq(1050L), anyInt());
        order.verify(dispatcher).dispatchPassiveTick(eq(1050L), anyInt());
        order.verify(dispatcher).dispatchSpawnTick(1050L);
        order.verify(dispatcher).dispatchRushTimingTick(1050L);
        order.verify(dispatcher).dispatchSightTick(1050L);

        clearInvocations(dispatcher);
        coordinator.pauseBattle();
        coordinator.processActorTick(1100L);
        verify(dispatcher, never()).dispatchAllPhaseTicks(anyLong(), anyLong());
    }

    @Test
    @DisplayName("robot phase 应排在 unit phase 之前，保证同帧输入被 unit phase 看见")
    void robotPhaseShouldExposeSameTickInputsToUnitPhase() {
        BattleTickDispatcher dispatcher = recordingDispatcher();
        BattleLifecycleState state = new BattleLifecycleState();
        state.setBattleState(SessionLifecycleState.IN_PROGRESS);
        BattleLifecycleCoordinator coordinator = coordinator(dispatcher,
            mock(BattleActorRuntime.class), mock(BattlePlayerMembershipService.class),
            mock(UnitRegistry.class), state);

        coordinator.processActorTick(1200L);

        InOrder order = inOrder(dispatcher);
        order.verify(dispatcher).dispatchRobotAiTick(1200L);
        order.verify(dispatcher).dispatchUnitTick(eq(1200L), anyLong());
    }

    @Test
    @DisplayName("stopInBattleThread 应收口 stop 标记与 unit 绑定清理")
    void stopInBattleThreadShouldMarkStoppedAndCleanupBindings() {
        BattleActorRuntime actorRuntime = mock(BattleActorRuntime.class);
        BattlePlayerMembershipService membershipService = mock(BattlePlayerMembershipService.class);
        UnitRegistry unitRegistry = mock(UnitRegistry.class);

        BattleLifecycleCoordinator coordinator = coordinator(
            mock(BattleTickDispatcher.class), actorRuntime, membershipService, unitRegistry,
            new BattleLifecycleState());
        coordinator.stopInBattleThread();

        assertEquals(SessionLifecycleState.FINISHED, coordinator.getBattleState());
        verify(actorRuntime).markStoppedInBattleThread();
    }
    @Test
    @DisplayName("特化钩子应经 bindDependencies 注入并在生命周期节点被调用")
    void specializedLifecycleShouldBeDrivenThroughBinding() {
        GuideSpecializedLifecycle hooks = spy(new GuideSpecializedLifecycle());
        BattleLifecycleState state = new BattleLifecycleState();
        state.setBattleState(SessionLifecycleState.IN_PROGRESS);
        BattleLifecycleCoordinator target = bind(new BattleLifecycleCoordinator(
            mock(BattleActorRuntime.class), mock(BattlePlayerMembershipService.class),
            mock(UnitRegistry.class),
            new BattleDataSource(new UnitTable(), new PlayerBindingTable()), state,
            mock(BattleReconnectSnapshotService.class), mock(BattleSightRegistrationService.class)),
            mock(BattleTickDispatcher.class), hooks);

        target.processActorTick(1_000L);
        verify(hooks).onSpecializedHeartbeat(eq(1_000L), anyLong());
        verify(hooks).onSpecializedTimeout(1_000L);
        target.stopInBattleThread();
        verify(hooks).onBattleFinished();
    }
}
