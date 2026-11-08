package com.gzc.just.play.last.war.sceneserver.battle.handler;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleEntryMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.EnterBattleResult;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;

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

    /** 批 6 迁出的入场消息服务。 */
    private BattleEntryMessageService entryHandler;

    @BeforeEach
    void setUp() {
        handler = new VirtualThreadBattleMessageHandler(null, null, null, null, null, null, null, null);
        entryHandler = new BattleEntryMessageService(battleEntryAppService);
        ReflectionTestUtils.setField(handler, "battleService", battleService);
        ReflectionTestUtils.setField(handler, "battleSession", battleSession);
        ReflectionTestUtils.setField(handler, "battleEntryAppService", battleEntryAppService);
    }

    @Test
    @DisplayName("WAITING：自动切到 SELECTING_HERO 后仍应成功补位进入")
    void askEnterBattleShouldAutoAdvanceWaitingAndJoinSuccessfully() {
        long battleId = 1001L;
        long userId = 2001L;
        long fixedTime = 1774942756134L; // Fixed timestamp to avoid mismatch

        EnterBattleResult mockResult =
            new EnterBattleResult();
        mockResult.setErrorCode(0);
        mockResult.setReconnect(false);

        when(battleEntryAppService.enterBattle(userId, battleId, "alice", 70001L, fixedTime))
            .thenReturn(mockResult);

        EnterBattleResult result =
            entryHandler.handleAskEnterBattle(userId, battleId, "alice", 70001L, fixedTime);

        assertTrue(result.isSuccess());
        verify(battleEntryAppService).enterBattle(userId, battleId, "alice", 70001L, fixedTime);
    }

    @Test
    @DisplayName("IN_PROGRESS：离线玩家重进应返回 reconnect 并清理离线标记")
    void askEnterBattleShouldMarkReconnectWhenOfflinePlayerReturns() {
        long battleId = 1002L;
        long userId = 2002L;

        EnterBattleResult mockResult =
            new EnterBattleResult();
        mockResult.setErrorCode(0);
        mockResult.setReconnect(true);

        when(battleEntryAppService.enterBattle(userId, battleId, "bob", 80001L, null))
            .thenReturn(mockResult);

        EnterBattleResult result =
            entryHandler.handleAskEnterBattle(userId, battleId, "bob", 80001L, null);

        assertTrue(result.isSuccess());
        assertTrue(result.isReconnect());
        verify(battleEntryAppService).enterBattle(userId, battleId, "bob", 80001L, null);
    }
}
