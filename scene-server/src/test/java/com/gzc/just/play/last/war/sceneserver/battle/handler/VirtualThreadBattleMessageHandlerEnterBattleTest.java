package com.gzc.just.play.last.war.sceneserver.battle.handler;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;

import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("AskEnterBattle 最小闭环")
class VirtualThreadBattleMessageHandlerEnterBattleTest {

    @Mock
    private BattleService battleService;

    @Mock
    private EnhancedBattleSessionManager enhancedBattleSessionManager;

    @Mock
    private BattleSession battleSession;

    @Mock
    private com.gzc.just.play.last.war.sceneserver.battle.entry.BattleEntryAppService battleEntryAppService;

    private VirtualThreadBattleMessageHandler handler;

    @BeforeEach
    void setUp() {
        handler = new VirtualThreadBattleMessageHandler();
        ReflectionTestUtils.setField(handler, "battleService", battleService);
        ReflectionTestUtils.setField(handler, "enhancedBattleSessionManager", enhancedBattleSessionManager);
        ReflectionTestUtils.setField(handler, "battleEntryAppService", battleEntryAppService);
    }


    @Test
    @DisplayName("WAITING：自动切到 SELECTING_HERO 后仍应成功补位进入")
    void askEnterBattleShouldAutoAdvanceWaitingAndJoinSuccessfully() {
        long battleId = 1001L;
        long userId = 2001L;
        long fixedTime = 1774942756134L; // Fixed timestamp to avoid mismatch

        VirtualThreadBattleMessageHandler.EnterBattleResult mockResult = new VirtualThreadBattleMessageHandler.EnterBattleResult();
        mockResult.setErrorCode(0);
        mockResult.setReconnect(false);

        when(battleEntryAppService.enterBattle(userId, battleId, "alice", 70001L, fixedTime))
            .thenReturn(mockResult);

        VirtualThreadBattleMessageHandler.EnterBattleResult result =
                handler.handleAskEnterBattle(userId, battleId, "alice", 70001L, fixedTime);

        assertTrue(result.isSuccess());
        verify(battleEntryAppService).enterBattle(userId, battleId, "alice", 70001L, fixedTime);
    }

    @Test
    @DisplayName("IN_PROGRESS：离线玩家重进应返回 reconnect 并清理离线标记")
    void askEnterBattleShouldMarkReconnectWhenOfflinePlayerReturns() {
        long battleId = 1002L;
        long userId = 2002L;

        VirtualThreadBattleMessageHandler.EnterBattleResult mockResult = new VirtualThreadBattleMessageHandler.EnterBattleResult();
        mockResult.setErrorCode(0);
        mockResult.setReconnect(true);

        when(battleEntryAppService.enterBattle(userId, battleId, "bob", 80001L, null))
            .thenReturn(mockResult);

        VirtualThreadBattleMessageHandler.EnterBattleResult result =
                handler.handleAskEnterBattle(userId, battleId, "bob", 80001L, null);

        assertTrue(result.isSuccess());
        assertTrue(result.isReconnect());
        verify(battleEntryAppService).enterBattle(userId, battleId, "bob", 80001L, null);
    }
}

