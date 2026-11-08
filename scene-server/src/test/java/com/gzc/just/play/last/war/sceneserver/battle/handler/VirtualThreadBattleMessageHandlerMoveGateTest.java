package com.gzc.just.play.last.war.sceneserver.battle.handler;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleCommand;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleThreadContext;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.move.BattleMovementAppService;
import com.gzc.just.play.last.war.sceneserver.battle.move.BattleMovementMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.move.MoveRejectStateSyncService;
import com.gzc.just.play.last.war.sceneserver.battle.move.NavigationService;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMovementAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerRuntimeService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.SkillManager;
import com.gzc.just.play.last.war.sceneserver.skill.SkillState;

@ExtendWith(MockitoExtension.class)
@DisplayName("Move 输入门禁：USING 且不可停时拒绝移动并停止当前位移")
class VirtualThreadBattleMessageHandlerMoveGateTest {

    @Mock
    private BattleService battleService;

    @Mock
    private EnhancedBattleSessionManager enhancedBattleSessionManager;

    @Mock
    private BattleInfo battleInfo;

    @Mock
    private BattleUserInfo battleUserInfo;

    @Mock
    private BattleSession battleSession;

    @Mock
    private BattleThreadContext threadContext;

    @Mock
    private BattlePlayerRuntimeService playerRuntimeService;

    @Mock
    private GameUnit unit;

    @Mock
    private BattleMovementAccess movementAccess;

    @Mock
    private SkillManager skillManager;

    @Mock
    private NavigationService navigationService;

    private VirtualThreadBattleMessageHandler handler;

    /** 批 5 迁出的移动消息服务。 */
    private BattleMovementMessageService movementHandler;

    @BeforeEach
    void setUp() throws Exception {
        lenient().when(unit.getMovementAccess()).thenReturn(movementAccess);
        handler = new VirtualThreadBattleMessageHandler(null, null, null, null, null, null, null, null);
        movementHandler = new BattleMovementMessageService(battleSession, battleService);
        ReflectionTestUtils.setField(handler, "battleService", battleService);
        ReflectionTestUtils.setField(handler, "battleSession", battleSession);

        MoveRejectStateSyncService moveRejectStateSyncService =
            new MoveRejectStateSyncService(enhancedBattleSessionManager);
        BattleMovementAppService battleMovementAppService = new BattleMovementAppService(
            threadContext, battleSession, playerRuntimeService, moveRejectStateSyncService,
            navigationService, guid -> battleUserInfo);
        lenient().when(battleSession.getMovementAppService()).thenReturn(battleMovementAppService);

        when(battleInfo.getBattleId()).thenReturn(101L);

        when(battleService.getUserBattle(1L)).thenReturn(battleInfo);

        lenient().when(battleSession.getBattleId()).thenReturn(101L);

        when(playerRuntimeService.getPlayerHeroObjGuid(1L)).thenReturn(1001L);
        when(battleSession.getUnit(1001L)).thenReturn(unit);
        lenient().when(battleSession.getSkillManager(1001L)).thenReturn(skillManager);

        lenient().when(unit.isUnderControl()).thenReturn(false);
        lenient().when(unit.isStunned()).thenReturn(false);
        lenient().when(unit.isRooted()).thenReturn(false);

        lenient().when(skillManager.tryPrepareForMove()).thenReturn(false);

        doAnswer(invocation -> {
            BattleCommand cmd = invocation.getArgument(0);
            cmd.execute(battleSession);
            return true;
        }).when(threadContext).submitCommand(any(BattleCommand.class));
    }

    @Test
    @DisplayName("MoveDir：USING 且不可停时应 stopMove(false) 并立即回显 UsingSkillState")
    void moveDirShouldStopAndResyncUsingStateWhenCancelFailed() {
        when(unit.isInSkillSyncState()).thenReturn(true);
        when(unit.getSkillSyncState()).thenReturn(SkillState.USING);
        when(unit.getSkillSyncSkillId()).thenReturn(9001);
        when(unit.getSkillSyncTargetGuid()).thenReturn(2002L);
        when(unit.getPosX()).thenReturn(10.0);
        when(unit.getPosZ()).thenReturn(20.0);

        movementHandler.handlePlayerMove(1L, 1.0, 0.0);

        verify(movementAccess).stopMove(unit, false);
        verify(movementAccess, never()).startMove(eq(unit), any(), anyDouble());
        verify(enhancedBattleSessionManager).broadcastToBattle(
                eq(101L),
                any(),
                eq(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectUsingSkillState_VALUE)
        );
    }

    @Test
    @DisplayName("MoveTar：取消失败时应 stopMove(false)，且回显 FreeState（非技能态）")
    void moveTarShouldStopAndResyncFreeStateWhenCancelFailed() {
        when(unit.isInSkillSyncState()).thenReturn(false);
        when(unit.getPosX()).thenReturn(10.0);
        when(unit.getPosZ()).thenReturn(20.0);

        movementHandler.handleMoveToPosition(1L, 10.0, 20.0);

        verify(movementAccess).stopMove(unit, false);
        verify(movementAccess, never()).moveToPosition(eq(unit), anyDouble(), anyDouble(), anyDouble());
        verify(enhancedBattleSessionManager).broadcastToBattle(
                eq(101L),
                any(),
                eq(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState_VALUE)
        );
    }

    @Test
    @DisplayName("MoveDir：受控拒绝时应 stopMove(false) 并回显 FreeState")
    void moveDirShouldResyncFreeStateWhenRejectedByControl() {
        when(unit.isUnderControl()).thenReturn(true);
        when(unit.isInSkillSyncState()).thenReturn(false);
        when(unit.getPosX()).thenReturn(10.0);
        when(unit.getPosZ()).thenReturn(20.0);

        movementHandler.handlePlayerMove(1L, 1.0, 0.0);

        verify(movementAccess).stopMove(unit, false);
        verify(skillManager, never()).tryPrepareForMove();
        verify(enhancedBattleSessionManager).broadcastToBattle(
                eq(101L),
                any(),
                eq(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState_VALUE)
        );
    }

    @Test
    @DisplayName("MoveTar：受控拒绝时应 stopMove(false) 并回显 FreeState")
    void moveTarShouldResyncFreeStateWhenRejectedByControl() {
        when(unit.isUnderControl()).thenReturn(true);
        when(unit.isInSkillSyncState()).thenReturn(false);
        when(unit.getPosX()).thenReturn(10.0);
        when(unit.getPosZ()).thenReturn(20.0);
        when(battleSession.getSightSystem()).thenReturn(null);

        movementHandler.handleMoveToPosition(1L, 10.0, 20.0);

        verify(movementAccess).stopMove(unit, false);
        verify(skillManager, never()).tryPrepareForMove();
        verify(enhancedBattleSessionManager).broadcastToBattle(
                eq(101L),
                any(),
                eq(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState_VALUE)
        );
    }

    @Test
    @DisplayName("MoveDir：连续拒绝输入在节流窗口内仅回显一次状态")
    void moveDirResyncShouldBeThrottledInWindow() {
        when(unit.isInSkillSyncState()).thenReturn(true);
        when(unit.getSkillSyncState()).thenReturn(SkillState.USING);
        when(unit.getSkillSyncSkillId()).thenReturn(9001);
        when(unit.getSkillSyncTargetGuid()).thenReturn(2002L);
        when(unit.getPosX()).thenReturn(10.0);
        when(unit.getPosZ()).thenReturn(20.0);

        movementHandler.handlePlayerMove(1L, 1.0, 0.0);
        movementHandler.handlePlayerMove(1L, 1.0, 0.0);

        verify(movementAccess, times(2)).stopMove(unit, false);
        verify(enhancedBattleSessionManager, times(1)).broadcastToBattle(
                eq(101L),
                any(),
                eq(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectUsingSkillState_VALUE)
        );
    }

    @Test
    @DisplayName("MoveDir：节流窗口内状态从 Using 切到 Free 时应分别回显")
    void moveDirResyncShouldNotDropDifferentStateBucketsInWindow() {
        when(unit.isInSkillSyncState()).thenReturn(true, true, false, false);
        when(unit.getSkillSyncState()).thenReturn(SkillState.USING);
        when(unit.getSkillSyncSkillId()).thenReturn(9001);
        when(unit.getSkillSyncTargetGuid()).thenReturn(2002L);
        when(unit.getPosX()).thenReturn(10.0);
        when(unit.getPosZ()).thenReturn(20.0);

        movementHandler.handlePlayerMove(1L, 1.0, 0.0);
        movementHandler.handlePlayerMove(1L, 1.0, 0.0);

        verify(movementAccess, times(2)).stopMove(unit, false);
        verify(enhancedBattleSessionManager, times(1)).broadcastToBattle(
                eq(101L),
                any(),
                eq(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectUsingSkillState_VALUE)
        );
        verify(enhancedBattleSessionManager, times(1)).broadcastToBattle(
                eq(101L),
                any(),
                eq(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState_VALUE)
        );
    }

    @Test
    @DisplayName("MoveTar：通过门禁后应委托 NavigationService 执行导航")
    void moveTarShouldDelegateNavigationAfterGatePassed() {
        when(skillManager.tryPrepareForMove()).thenReturn(true);

        movementHandler.handleMoveToPosition(1L, 11.0, 21.0);

        verify(movementAccess, never()).stopMove(unit, false);
        verify(navigationService).moveToPosition(battleSession, 1L, unit, 11.0, 21.0,
                BattleMovementMessageService.DEFAULT_MOVE_SPEED);
    }

}
