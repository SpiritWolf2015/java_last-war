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

    private VirtualThreadBattleMessageHandler handler;

    @BeforeEach
    void setUp() {
        handler = new VirtualThreadBattleMessageHandler();
        ReflectionTestUtils.setField(handler, "battleService", battleService);
        ReflectionTestUtils.setField(handler, "enhancedBattleSessionManager", enhancedBattleSessionManager);
    }


    @Test
    @DisplayName("WAITING：自动切到 SELECTING_HERO 后仍应成功补位进入")
    void askEnterBattleShouldAutoAdvanceWaitingAndJoinSuccessfully() {
        long battleId = 1001L;
        long userId = 2001L;

        BattleInfo battle = new BattleInfo();
        battle.setBattleId(battleId);
        battle.setStatus(BattleInfo.BattleStatus.WAITING);

        BattleUserInfo userInfo = new BattleUserInfo();
        userInfo.setBattleId(battleId);
        userInfo.setUserId(userId);
        userInfo.setCharacterTypeId(31001);
        battle.getBattleUsers().put(userId, userInfo);

        when(battleService.getBattleInfo(battleId)).thenReturn(battle);
        when(battleService.getPlayerBattleStats(userId)).thenReturn(null, userInfo);
        when(battleService.joinBattle(battleId, userId, "alice", 70001L)).thenReturn(true);

        VirtualThreadBattleMessageHandler.EnterBattleResult result =
                handler.handleAskEnterBattle(userId, battleId, "alice", 70001L, System.currentTimeMillis() - 200L);

        assertTrue(result.isSuccess());
        assertEquals(BattleInfo.BattleStatus.SELECTING_HERO, battle.getStatus());
        assertTrue(battle.getSelectHeroDeadline() > 0L);
        assertNotNull(result.getHeroList());
        assertEquals(1, result.getHeroList().getHeroidCount());
        assertEquals(31001, result.getHeroList().getHeroid(0));
        assertNotNull(result.getBattleStateChange());
        assertEquals(2, result.getBattleStateChange().getState());
        verify(battleService).joinBattle(battleId, userId, "alice", 70001L);
    }

    @Test
    @DisplayName("IN_PROGRESS：离线玩家重进应返回 reconnect 并清理离线标记")
    void askEnterBattleShouldMarkReconnectWhenOfflinePlayerReturns() {
        long battleId = 1002L;
        long userId = 2002L;

        BattleInfo battle = new BattleInfo();
        battle.setBattleId(battleId);
        battle.setStatus(BattleInfo.BattleStatus.IN_PROGRESS);

        BattleUserInfo userInfo = new BattleUserInfo();
        userInfo.setBattleId(battleId);
        userInfo.setUserId(userId);
        userInfo.setCharacterTypeId(32001);
        userInfo.setPosition(3);
        userInfo.setHeroChoosed(true);
        userInfo.setOffline(true);
        userInfo.setOfflineTime(123456L);
        battle.getBattleUsers().put(userId, userInfo);


        when(battleService.getBattleInfo(battleId)).thenReturn(battle);
        when(battleService.getPlayerBattleStats(userId)).thenReturn(userInfo);
        when(enhancedBattleSessionManager.getBattleSession(battleId)).thenReturn(battleSession);

        VirtualThreadBattleMessageHandler.EnterBattleResult result =
                handler.handleAskEnterBattle(userId, battleId, "bob", 80001L, null);


        assertTrue(result.isSuccess());
        assertTrue(result.isReconnect());
        assertFalse(userInfo.getOffline());
        assertTrue(userInfo.getReconnected());
        assertNull(userInfo.getOfflineTime());
        assertNotNull(result.getReconnectInfo());
        assertEquals(GSToGC.MsgID.eMsgToGCFromCS_NotifyReconnectInfo, result.getReconnectInfo().getMsgid());
        assertEquals(5, result.getReconnectInfo().getBattlestate());
        assertEquals(1, result.getReconnectInfo().getReconnectinfoCount());
        GSToGC.NotifyReconnectInfo.ReconnectInfo reconnectInfo = result.getReconnectInfo().getReconnectinfo(0);
        assertEquals(3, reconnectInfo.getPos());
        assertEquals(userId, reconnectInfo.getGuid());
        assertEquals("bob", reconnectInfo.getNickname());
        assertEquals(32001, reconnectInfo.getHeroid());
        assertTrue(reconnectInfo.getIfselected());
        assertNotNull(result.getBattleStateChange());
        assertEquals(5, result.getBattleStateChange().getState());
        verify(battleService, never()).joinBattle(battleId, userId, "bob", 80001L);
        verify(battleSession).sendReconnectHeroPrivateSnapshots(userId);


    }
}

