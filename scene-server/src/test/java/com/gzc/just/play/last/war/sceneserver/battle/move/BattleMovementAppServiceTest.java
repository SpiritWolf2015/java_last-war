package com.gzc.just.play.last.war.sceneserver.battle.move;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.ai.HeroAiState;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleThreadContext;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.UnitMovementState;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMovementAppService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroAiStateService;
import com.gzc.just.play.last.war.sceneserver.battle.system.MoveDirCalcService;
import com.gzc.just.play.last.war.sceneserver.battle.system.MoveDirResultService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillStateService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerRuntimeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.HeroRuntime;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.process.BattleService;
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.process.UnitSkillManagerAccess;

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

    @Mock(answer = org.mockito.Answers.RETURNS_DEEP_STUBS)
    private BattleSession battleSession;

    @Mock
    private BattleThreadContext threadContext;

    @Mock
    private BattleUnitLookup unitLookup;

    @Mock
    private BattlePlayerRuntimeService playerRuntimeService;

    /** 必须是 Hero：意图状态随英雄 AI 组件存储，非英雄单位不参与清理。 */
    @Mock
    private Hero unit;

    @Mock
    private BattleCapabilityBundle movementAccess;

    /** 真实运行态：状态变更已迁入 HeroAiStateUtils，SHALL 断言字段而非校验已迁走的方法。 */
    private HeroAiState heroAi;

    @Mock
    private UnitSkillManagerAccess skillManager;

    @Mock
    private NavigationService navigationService;

    private BattleMovementAppService battleMovementAppService;

    @BeforeEach
    void setUp() {
        heroAi = new HeroAiState(unit);
        lenient().when(unit.getBattleSession()).thenReturn(movementAccess);
        MoveRejectStateSyncService moveRejectStateSyncService =
            new MoveRejectStateSyncService(enhancedBattleSessionManager,
                                battleSession.getCapabilityBundle(), QuerySupport.dao(), QuerySupport.access(),
                    new SkillStateService());
        battleMovementAppService = new BattleMovementAppService(unitLookup, playerRuntimeService,
                        moveRejectStateSyncService, navigationService, guid -> battleUserInfo,
                QuerySupport.dao(), QuerySupport.access(),
            new HeroAiStateService(), new MoveDirResultService(),
                new MoveDirCalcService(BattleValueFactoryServices.DAO), BattleUserInfoServices.DAO,
                BattleValueFactoryServices.DAO);

        lenient().when(enhancedBattleSessionManager.getBattleSession(101L)).thenReturn(battleSession);
        lenient().when(battleSession.getCapabilityBundle().getBattleId()).thenReturn(101L);
        when(playerRuntimeService.getPlayerHeroObjGuid(1L)).thenReturn(1001L);
        when(unitLookup.getUnit(1001L)).thenReturn(unit);
        lenient().when(unitLookup.getSkillManager(1001L)).thenReturn(skillManager);
        lenient().when(unit.isStunned()).thenReturn(false);
        lenient().when(unit.isRooted()).thenReturn(false);
        lenient().when(unit.getPosX()).thenReturn(10.0);
        lenient().when(unit.getPosZ()).thenReturn(20.0);
        lenient().when(battleSession.getCapabilityBundle().getSightSystem()).thenReturn(null);
        lenient().when(unit.getHeroAi()).thenReturn(heroAi);
    }

    @Test
    @DisplayName("MoveDir：应驱动单位朝方向起步")
    void moveByDirectionShouldStartMove() {
        when(skillManager.tryPrepareForMove()).thenReturn(true);
        ArgumentCaptor<Vector3> directionCaptor = ArgumentCaptor.forClass(Vector3.class);

        battleMovementAppService.moveByDirection(1L, 0.6, 0.8, 6.0);

        verify(battleUserInfo).setOffline(false);
        verify(battleUserInfo).setReconnected(false);
        verify(movementAccess).startMove(eq(unit), directionCaptor.capture(), eq(6.0));
        Vector3 direction = directionCaptor.getValue();
        assertEquals(0.6, direction.getX(), 1e-6);
        assertEquals(0.8, direction.getZ(), 1e-6);
    }

    @Test
    @DisplayName("MoveTar：通过门禁后应更新 heroRuntime 并委托 NavigationService")
    void moveToShouldUpdateHeroRuntimeAndDelegateNavigation() {
        when(playerRuntimeService.getHeroRuntime(1001L)).thenReturn(new HeroRuntime(1001L, 1, 13001, 3, 4, 45));
        when(skillManager.tryPrepareForMove()).thenReturn(true);

        heroAi.setAutoAttacking(true);
        heroAi.setStandAttacking(true);
        heroAi.setChasingSkill(true);

        battleMovementAppService.moveTo(1L, 11.0, 21.0, 6.0);

        assertFalse(heroAi.isAutoAttacking());
        assertFalse(heroAi.isStandAttacking());
        assertFalse(heroAi.isChasingSkill());
        verify(playerRuntimeService).updateHeroPos(1001L, 11, 21, 45);

        verify(navigationService).moveToPosition(1L, unit, 11.0, 21.0, 6.0);

        verify(movementAccess, never()).stopMove(unit, false);
    }

    @Test
    @DisplayName("MoveTar：受控拒绝时应 stopMove(false) 并回显 FreeState")
    void moveToShouldRejectAndResyncWhenControlled() {
        UnitMovementState movement = new UnitMovementState();
        movement.underControl = true;
        when(unit.getMovement()).thenReturn(movement);

        battleMovementAppService.moveTo(1L, 11.0, 21.0, 6.0);

        verify(movementAccess).stopMove(unit, false);
        verify(skillManager, never()).tryPrepareForMove();
        verify(enhancedBattleSessionManager).broadcastToBattle(
                eq(101L),
                any(),
                eq(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState_VALUE)
        );
        verify(navigationService, never())
                .moveToPosition(anyLong(), any(), anyDouble(), anyDouble(), anyDouble());
    }

    @Test
    @DisplayName("StopMove：应同步当前位置并回显 FreeState")
    void stopMoveShouldSyncFreeState() {
        lenient().when(unit.getDirectionZ()).thenReturn(1.0f);
        battleMovementAppService.stopMove(1L);

        verify(movementAccess).stopMove(unit);
        verify(playerRuntimeService).updateHeroPos(1001L, 10, 20, 90);
        verify(enhancedBattleSessionManager).broadcastToBattle(
                eq(101L),
                any(),
                eq(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState_VALUE)
        );
    }
}
