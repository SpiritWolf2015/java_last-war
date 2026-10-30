package com.gzc.just.play.last.war.sceneserver.battle.move;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleCommand;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import com.gzc.just.play.last.war.sceneserver.battle.util.BattleCommandExecutor;
import com.gzc.just.play.last.war.sceneserver.battle.world.HeroRuntime;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.SkillManager;

@ExtendWith(MockitoExtension.class)
@DisplayName("BattleMovementAppService 编排")
class BattleMovementAppServiceTest {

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

    private BattleMovementAppService battleMovementAppService;

    @BeforeEach
    void setUp() {
        BattleCommandExecutor battleCommandExecutor = new BattleCommandExecutor();
        ReflectionTestUtils.setField(battleCommandExecutor, "battleService", battleService);
        ReflectionTestUtils.setField(battleCommandExecutor, "enhancedBattleSessionManager",
            enhancedBattleSessionManager);

        battleMovementAppService = new BattleMovementAppService();
        ReflectionTestUtils.setField(battleMovementAppService, "battleService", battleService);
        ReflectionTestUtils.setField(battleMovementAppService, "battleCommandExecutor", battleCommandExecutor);
        ReflectionTestUtils.setField(battleMovementAppService, "navigationService", navigationService);

        MoveRejectStateSyncService moveRejectStateSyncService = new MoveRejectStateSyncService();
        ReflectionTestUtils.setField(moveRejectStateSyncService, "enhancedBattleSessionManager",
            enhancedBattleSessionManager);
        ReflectionTestUtils.setField(battleMovementAppService, "moveRejectStateSyncService",
            moveRejectStateSyncService);

        when(battleInfo.getBattleId()).thenReturn(101L);
        when(battleService.getUserBattle(1L)).thenReturn(battleInfo);
        lenient().when(battleService.getPlayerBattleStats(1L)).thenReturn(battleUserInfo);

        when(enhancedBattleSessionManager.getBattleSession(101L)).thenReturn(battleSession);
        lenient().when(battleSession.getBattleId()).thenReturn(101L);
        when(battleSession.getPlayerHeroObjGuid(1L)).thenReturn(1001L);
        when(battleSession.getUnit(1001L)).thenReturn(unit);
        lenient().when(battleSession.getSkillManager(1001L)).thenReturn(skillManager);
        lenient().when(unit.isUnderControl()).thenReturn(false);
        lenient().when(unit.isStunned()).thenReturn(false);
        lenient().when(unit.isRooted()).thenReturn(false);
        lenient().when(unit.getPosX()).thenReturn(10.0);
        lenient().when(unit.getPosZ()).thenReturn(20.0);
        lenient().when(unit.getDirectionAngle()).thenReturn((float) Math.toRadians(90.0));
        lenient().when(battleSession.getSightSystem()).thenReturn(null);

        doAnswer(invocation -> {
            BattleCommand command = invocation.getArgument(0);
            command.execute(battleSession);
            return true;
        }).when(battleSession).submitCommand(any(BattleCommand.class));
    }

    @Test
    @DisplayName("MoveDir：应记录持续移动意图并驱动单位朝方向起步")
    void moveByDirectionShouldRememberIntentAndStartMove() {
        when(skillManager.tryPrepareForMove()).thenReturn(true);
        ArgumentCaptor<Vector3> directionCaptor = ArgumentCaptor.forClass(Vector3.class);

        battleMovementAppService.moveByDirection(1L, 0.6, 0.8, 6.0);

        verify(battleUserInfo).setOffline(false);
        verify(battleUserInfo).setReconnected(false);
        verify(unit).startMove(directionCaptor.capture(), eq(6.0));
        Vector3 direction = directionCaptor.getValue();
        assertEquals(0.6, direction.getX(), 1e-6);
        assertEquals(0.8, direction.getZ(), 1e-6);
        assertTrue(getDirectionalMoveIntents().containsKey(1L), "MoveDir 应在 movement 服务内保留持续移动意图");
    }

    @Test
    @DisplayName("MoveTar：通过门禁后应更新 heroRuntime 并委托 NavigationService")
    void moveToShouldUpdateHeroRuntimeAndDelegateNavigation() {
        when(battleSession.getHeroRuntime(1001L)).thenReturn(new HeroRuntime(1001L, 1, 13001, 3, 4, 45));
        when(skillManager.tryPrepareForMove()).thenReturn(true);

        battleMovementAppService.moveTo(1L, 11.0, 21.0, 6.0);

        verify(battleSession).clearAutoAttack(1L);
        verify(battleSession).clearStandAttack(1L);
        verify(battleSession).updateHeroPos(1001L, 11, 21, 45);

        verify(navigationService).moveToPosition(battleSession, 1L, unit, 11.0, 21.0, 6.0);

        verify(unit, never()).stopMove(false);
    }

    @Test
    @DisplayName("MoveTar：受控拒绝时应 stopMove(false) 并回显 FreeState")
    void moveToShouldRejectAndResyncWhenControlled() {
        when(unit.isUnderControl()).thenReturn(true);
        when(unit.isInSkillSyncState()).thenReturn(false);

        battleMovementAppService.moveTo(1L, 11.0, 21.0, 6.0);

        verify(unit).stopMove(false);
        verify(skillManager, never()).tryPrepareForMove();
        verify(enhancedBattleSessionManager).broadcastToBattle(
                eq(101L),
                any(),
                eq(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState_VALUE)
        );
        verify(navigationService, never())
                .moveToPosition(any(), anyLong(), any(), anyDouble(), anyDouble(), anyDouble());
    }

    @Test
    @DisplayName("StopMove：应清理移动意图、同步当前位置并回显 FreeState")
    void stopMoveShouldCleanupIntentAndSyncFreeState() {
        when(skillManager.tryPrepareForMove()).thenReturn(true);
        battleMovementAppService.moveByDirection(1L, 1.0, 0.0, 6.0);
        assertTrue(getDirectionalMoveIntents().containsKey(1L));

        battleMovementAppService.stopMove(1L);

        verify(unit).stopMove();
        verify(battleSession).updateHeroPos(1001L, 10, 20, 90);
        verify(enhancedBattleSessionManager).broadcastToBattle(
                eq(101L),
                any(),
                eq(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState_VALUE)
        );
        assertFalse(getDirectionalMoveIntents().containsKey(1L), "StopMove 后应移除持续移动意图");
    }

    @SuppressWarnings("unchecked")
    private Map<Long, Object> getDirectionalMoveIntents() {
        return (Map<Long, Object>) ReflectionTestUtils.getField(battleMovementAppService, "directionalMoveIntents");
    }
}
