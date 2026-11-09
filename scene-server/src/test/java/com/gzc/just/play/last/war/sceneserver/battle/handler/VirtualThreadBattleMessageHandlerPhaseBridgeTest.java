package com.gzc.just.play.last.war.sceneserver.battle.handler;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleCommand;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattlePlayerStateMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;

@ExtendWith(MockitoExtension.class)
@DisplayName("战前 phase 消息处理桥接")
class VirtualThreadBattleMessageHandlerPhaseBridgeTest {

    @Mock
    private BattleService battleService;

    @Mock
    private EnhancedBattleSessionManager enhancedBattleSessionManager;

    @Mock
    private BattleInfo battleInfo;

    @Mock
    private BattleSession battleSession;

    private VirtualThreadBattleMessageHandler handler;

    /** 批 7 迁出的玩家状态消息服务。 */
    private BattlePlayerStateMessageService playerStateHandler;

    @BeforeEach
    void setUp() {
        handler = new VirtualThreadBattleMessageHandler(null, null, null, null, null, null, null, null);
        ReflectionTestUtils.setField(handler, "battleService", battleService);
        ReflectionTestUtils.setField(handler, "battleSession", battleSession);
        playerStateHandler = new BattlePlayerStateMessageService(battleService, battleSession);

        when(battleInfo.getBattleId()).thenReturn(101L);
        when(battleService.getUserBattle(1L)).thenReturn(battleInfo);
    }

    @Test
    @DisplayName("AskSelectRunePage：应在 battle command 中桥接到 BattleService.selectRunePage")
    void selectRunePageShouldBridgeToBattleServiceInsideCommand() throws Exception {
        ArgumentCaptor<BattleCommand> commandCaptor = ArgumentCaptor.forClass(BattleCommand.class);
        when(battleSession.submitCommand(commandCaptor.capture())).thenReturn(true);

        playerStateHandler.handleSelectRunePage(1L, 2);

        BattleCommand cmd = commandCaptor.getValue();
        assertNotNull(cmd, "应提交 battle command");
        cmd.execute(battleSession);

        verify(battleService).selectRunePage(1L, 2);
    }

    @Test
    @DisplayName("ReportLoadBattleComplete：应在 battle command 中桥接到 BattleService.markPlayerLoadComplete")
    void loadCompleteShouldBridgeToBattleServiceInsideCommand() throws Exception {
        ArgumentCaptor<BattleCommand> commandCaptor = ArgumentCaptor.forClass(BattleCommand.class);
        when(battleSession.submitCommand(commandCaptor.capture())).thenReturn(true);

        playerStateHandler.handleLoadBattleComplete(1L);

        BattleCommand cmd = commandCaptor.getValue();
        assertNotNull(cmd, "应提交 battle command");
        cmd.execute(battleSession);

        verify(battleService).markPlayerLoadComplete(1L);
    }

    @Test
    @DisplayName("ReportLoadBattleComplete：Playing 阶段重连应补发世界恢复并清空重连标记")
    void loadCompleteShouldReplayReconnectWorldSnapshotsWhenBattleAlreadyPlaying() throws Exception {
        BattleUserInfo userInfo = new BattleUserInfo();
        userInfo.setReconnected(true);
        when(battleService.getPlayerBattleStats(1L)).thenReturn(userInfo);
        when(battleSession.getBattleState()).thenReturn(BattleState.IN_PROGRESS);

        ArgumentCaptor<BattleCommand> commandCaptor = ArgumentCaptor.forClass(BattleCommand.class);
        when(battleSession.submitCommand(commandCaptor.capture())).thenReturn(true);

        playerStateHandler.handleLoadBattleComplete(1L);

        BattleCommand cmd = commandCaptor.getValue();
        assertNotNull(cmd, "应提交 battle command");
        cmd.execute(battleSession);

        verify(battleService).markPlayerLoadComplete(1L);
        verify(battleSession).sendReconnectWorldSnapshots(1L);
        assertFalse(userInfo.getReconnected());
    }
}
