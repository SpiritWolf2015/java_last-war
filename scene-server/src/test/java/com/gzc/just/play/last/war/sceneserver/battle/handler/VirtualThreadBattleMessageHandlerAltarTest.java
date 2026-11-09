package com.gzc.just.play.last.war.sceneserver.battle.handler;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleCommand;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattlePlayerStateMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;

@ExtendWith(MockitoExtension.class)
@DisplayName("16397 祭坛业务消息路由")
class VirtualThreadBattleMessageHandlerAltarTest {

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

        doAnswer(invocation -> {
            BattleCommand cmd = invocation.getArgument(0);
            cmd.execute(battleSession);
            return true;
        }).when(battleSession).submitCommand(any(BattleCommand.class));
    }

    @Test
    @DisplayName("16397 应路由到 BattleSession.reportAltarStrawSolder")
    void reportAltarStrawSolderShouldRouteToBattleSession() {
        GCToSS.ReportAltarStrawSolder msg = GCToSS.ReportAltarStrawSolder.newBuilder()
            .setIndex(102)
            .setType(22001)
            .build();

        playerStateHandler.handleReportAltarStrawSolder(1L, msg);

        verify(battleSession).reportAltarStrawSolder(1L, 102, 22001);
    }
}
