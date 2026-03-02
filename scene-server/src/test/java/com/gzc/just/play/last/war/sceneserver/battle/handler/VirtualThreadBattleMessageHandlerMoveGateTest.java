package com.gzc.just.play.last.war.sceneserver.battle.handler;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleCommand;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.SkillManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.doAnswer;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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

    private VirtualThreadBattleMessageHandler handler;

    @BeforeEach
    void setUp() throws Exception {
        handler = new VirtualThreadBattleMessageHandler();
        ReflectionTestUtils.setField(handler, "battleService", battleService);
        ReflectionTestUtils.setField(handler, "enhancedBattleSessionManager", enhancedBattleSessionManager);

        when(battleInfo.getBattleId()).thenReturn(101L);
        when(battleService.getUserBattle(1L)).thenReturn(battleInfo);
        when(enhancedBattleSessionManager.getBattleSession(101L)).thenReturn(battleSession);


        when(battleSession.getPlayerHeroObjGuid(1L)).thenReturn(1001L);
        when(battleSession.getUnit(1001L)).thenReturn(unit);
        when(battleSession.getSkillManager(1001L)).thenReturn(skillManager);

        when(unit.isUnderControl()).thenReturn(false);
        when(unit.isStunned()).thenReturn(false);
        when(unit.isRooted()).thenReturn(false);

        when(skillManager.tryPrepareForMove()).thenReturn(false);

        doAnswer(invocation -> {
            BattleCommand cmd = invocation.getArgument(0);
            cmd.execute(battleSession);
            return true;
        }).when(battleSession).submitCommand(any(BattleCommand.class));
    }

    @Test
    @DisplayName("MoveDir：取消失败时应 stopMove(false)，且不再 startMove")
    void moveDirShouldStopWhenCancelFailed() {
        when(battleService.getPlayerBattleStats(1L)).thenReturn(battleUserInfo);

        handler.handlePlayerMove(1L, 1.0, 0.0);

        verify(unit).stopMove(false);
        verify(unit, never()).startMove(any(), anyDouble());

    }


    @Test
    @DisplayName("MoveTar：取消失败时应 stopMove(false)，且不再 moveToPosition")
    void moveTarShouldStopWhenCancelFailed() {
        handler.handleMoveToPosition(1L, 10.0, 20.0);

        verify(unit).stopMove(false);
        verify(unit, never()).moveToPosition(anyDouble(), anyDouble(), anyDouble());

    }
}
