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
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.move.BattleMovementAppService;
import com.gzc.just.play.last.war.sceneserver.battle.move.MoveRejectStateSyncService;
import com.gzc.just.play.last.war.sceneserver.battle.move.NavigationService;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import com.gzc.just.play.last.war.sceneserver.battle.util.BattleCommandExecutor;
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
    private GameUnit unit;

    @Mock
    private SkillManager skillManager;

    @Mock
    private NavigationService navigationService;

    private VirtualThreadBattleMessageHandler handler;

    @BeforeEach
    void setUp() throws Exception {
        handler = new VirtualThreadBattleMessageHandler();
        ReflectionTestUtils.setField(handler, "battleService", battleService);
        ReflectionTestUtils.setField(handler, "enhancedBattleSessionManager", enhancedBattleSessionManager);

        MoveRejectStateSyncService moveRejectStateSyncService = new MoveRejectStateSyncService();
        ReflectionTestUtils.setField(moveRejectStateSyncService, "enhancedBattleSessionManager",
            enhancedBattleSessionManager);
        ReflectionTestUtils.setField(handler, "moveRejectStateSyncService", moveRejectStateSyncService);

        BattleCommandExecutor battleCommandExecutor = new BattleCommandExecutor();
        ReflectionTestUtils.setField(battleCommandExecutor, "battleService", battleService);
        ReflectionTestUtils.setField(battleCommandExecutor, "enhancedBattleSessionManager",
            enhancedBattleSessionManager);

        BattleMovementAppService battleMovementAppService = new BattleMovementAppService();
        ReflectionTestUtils.setField(battleMovementAppService, "battleService", battleService);
        ReflectionTestUtils.setField(battleMovementAppService, "battleCommandExecutor", battleCommandExecutor);
        ReflectionTestUtils.setField(battleMovementAppService, "navigationService", navigationService);
        ReflectionTestUtils.setField(battleMovementAppService, "moveRejectStateSyncService",
            moveRejectStateSyncService);
        ReflectionTestUtils.setField(handler, "battleMovementAppService", battleMovementAppService);

        when(battleInfo.getBattleId()).thenReturn(101L);

        when(battleService.getUserBattle(1L)).thenReturn(battleInfo);
        when(enhancedBattleSessionManager.getBattleSession(101L)).thenReturn(battleSession);

        lenient().when(battleSession.getBattleId()).thenReturn(101L);

        when(battleSession.getPlayerHeroObjGuid(1L)).thenReturn(1001L);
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
        }).when(battleSession).submitCommand(any(BattleCommand.class));
    }

    @Test
    @DisplayName("MoveDir：USING 且不可停时应 stopMove(false) 并立即回显 UsingSkillState")
    void moveDirShouldStopAndResyncUsingStateWhenCancelFailed() {
        when(battleService.getPlayerBattleStats(1L)).thenReturn(battleUserInfo);
        when(unit.isInSkillSyncState()).thenReturn(true);
        when(unit.getSkillSyncState()).thenReturn(SkillState.USING);
        when(unit.getSkillSyncSkillId()).thenReturn(9001);
        when(unit.getSkillSyncTargetGuid()).thenReturn(2002L);
        when(unit.getPosX()).thenReturn(10.0);
        when(unit.getPosZ()).thenReturn(20.0);

        handler.handlePlayerMove(1L, 1.0, 0.0);

        verify(unit).stopMove(false);
        verify(unit, never()).startMove(any(), anyDouble());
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

        handler.handleMoveToPosition(1L, 10.0, 20.0);

        verify(unit).stopMove(false);
        verify(unit, never()).moveToPosition(anyDouble(), anyDouble(), anyDouble());
        verify(enhancedBattleSessionManager).broadcastToBattle(
                eq(101L),
                any(),
                eq(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState_VALUE)
        );
    }

    @Test
    @DisplayName("MoveDir：受控拒绝时应 stopMove(false) 并回显 FreeState")
    void moveDirShouldResyncFreeStateWhenRejectedByControl() {
        when(battleService.getPlayerBattleStats(1L)).thenReturn(battleUserInfo);
        when(unit.isUnderControl()).thenReturn(true);
        when(unit.isInSkillSyncState()).thenReturn(false);
        when(unit.getPosX()).thenReturn(10.0);
        when(unit.getPosZ()).thenReturn(20.0);

        handler.handlePlayerMove(1L, 1.0, 0.0);

        verify(unit).stopMove(false);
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


        handler.handleMoveToPosition(1L, 10.0, 20.0);

        verify(unit).stopMove(false);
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
        when(battleService.getPlayerBattleStats(1L)).thenReturn(battleUserInfo);
        when(unit.isInSkillSyncState()).thenReturn(true);
        when(unit.getSkillSyncState()).thenReturn(SkillState.USING);
        when(unit.getSkillSyncSkillId()).thenReturn(9001);
        when(unit.getSkillSyncTargetGuid()).thenReturn(2002L);
        when(unit.getPosX()).thenReturn(10.0);
        when(unit.getPosZ()).thenReturn(20.0);

        handler.handlePlayerMove(1L, 1.0, 0.0);
        handler.handlePlayerMove(1L, 1.0, 0.0);

        verify(unit, times(2)).stopMove(false);
        verify(enhancedBattleSessionManager, times(1)).broadcastToBattle(
                eq(101L),
                any(),
                eq(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectUsingSkillState_VALUE)
        );
    }

    @Test
    @DisplayName("MoveDir：节流窗口内状态从 Using 切到 Free 时应分别回显")
    void moveDirResyncShouldNotDropDifferentStateBucketsInWindow() {
        when(battleService.getPlayerBattleStats(1L)).thenReturn(battleUserInfo);
        when(unit.isInSkillSyncState()).thenReturn(true, true, false, false);
        when(unit.getSkillSyncState()).thenReturn(SkillState.USING);
        when(unit.getSkillSyncSkillId()).thenReturn(9001);
        when(unit.getSkillSyncTargetGuid()).thenReturn(2002L);
        when(unit.getPosX()).thenReturn(10.0);
        when(unit.getPosZ()).thenReturn(20.0);

        handler.handlePlayerMove(1L, 1.0, 0.0);
        handler.handlePlayerMove(1L, 1.0, 0.0);

        verify(unit, times(2)).stopMove(false);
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

        handler.handleMoveToPosition(1L, 11.0, 21.0);

        verify(unit, never()).stopMove(false);
        verify(navigationService).moveToPosition(battleSession, 1L, unit, 11.0, 21.0,
                VirtualThreadBattleMessageHandler.DEFAULT_MOVE_SPEED);
    }

}
