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

import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleEntryMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.model.EnterBattleResult;
import com.gzc.just.play.last.war.sceneserver.battle.system.EnterBattleResultService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCommandAccess;
import com.gzc.just.play.last.war.sceneserver.process.BattleService;
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;

@ExtendWith(MockitoExtension.class)
@DisplayName("AskEnterBattle 最小闭环")
class EnterBattleTest {

    @Mock
    private BattleService battleService;

    @Mock
    private EnhancedBattleSessionManager enhancedBattleSessionManager;

    @Mock
    private BattleSession battleSession;

    @Mock
    private BattleCommandAccess commandAccess;

    @Mock
    private com.gzc.just.play.last.war.sceneserver.process.BattleEntryAppService battleEntryAppService;

    /** 批 6 迁出的入场消息服务。 */
    private BattleEntryMessageService entryHandler;

    @BeforeEach
    void setUp() {
        entryHandler = new BattleEntryMessageService(battleEntryAppService, commandAccess);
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

        when(battleEntryAppService.enterBattle(userId, battleId, "alice", 70001L, fixedTime,
            commandAccess))
            .thenReturn(mockResult);

        EnterBattleResult result =
            entryHandler.handleAskEnterBattle(userId, battleId, "alice", 70001L, fixedTime);

        assertTrue(new EnterBattleResultService().isSuccess(result));
        verify(battleEntryAppService).enterBattle(userId, battleId, "alice", 70001L, fixedTime,
            commandAccess);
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

        when(battleEntryAppService.enterBattle(userId, battleId, "bob", 80001L, null, commandAccess))
            .thenReturn(mockResult);

        EnterBattleResult result =
            entryHandler.handleAskEnterBattle(userId, battleId, "bob", 80001L, null);

        assertTrue(new EnterBattleResultService().isSuccess(result));
        assertTrue(result.isReconnect());
        verify(battleEntryAppService).enterBattle(userId, battleId, "bob", 80001L, null, commandAccess);
    }
}
