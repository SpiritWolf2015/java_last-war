package com.gzc.just.play.last.war.sceneserver.battle.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleCommand;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;
import com.gzc.just.play.last.war.sceneserver.config.BattlePhaseDurationConfig;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;

@DisplayName("BattleService：SelectRune 阶段对齐测试")
class BattleServiceSelectRunePhaseTest {

    private static void setField(Object target, String fieldName, Object value) {
        try {
            Field f = target.getClass().getDeclaredField(fieldName);
            f.setAccessible(true);
            f.set(target, value);
        } catch (Exception e) {
            throw new RuntimeException("Failed to set field: " + fieldName, e);
        }
    }

    /**
     * 心跳只投递 command、阶段推进由 owner 线程执行；单测里让 command 同步执行以模拟 owner 线程。
     */
    private static BattleSession sessionStub() {
        BattleSession session = mock(BattleSession.class);
        doAnswer(inv -> {
            BattleCommand cmd = inv.getArgument(0);
            try {
                cmd.execute(session);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return true;
        }).when(session).submitCommand(any(BattleCommand.class));
        return session;
    }

    @Test
    @DisplayName("selectRunePage：全员选完后从 SELECTING_RUNE 进入 LOADING")
    void selectRunePageShouldAdvanceToLoadingWhenAllSelected() {
        BattleService svc = new BattleService();

        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        GateServerManager gateServerManager = mock(GateServerManager.class);

        setField(svc, "enhancedBattleSessionManager", mgr);
        setField(svc, "gateServerManager", gateServerManager);
        // 无容器场景：进程级单例由用例显式构造后注入（禁止手写单例/字段兜底）
        setField(svc, "battlePhaseDurations", new BattlePhaseDurationConfig());

        BattleInfo battle = new BattleInfo();
        battle.setBattleId(123L);
        battle.setStatus(BattleState.SELECTING_RUNE);
        battle.setSelectRuneDeadline(System.currentTimeMillis() + 60_000L);

        long u1 = 101L;
        long u2 = 202L;

        BattleUserInfo bu1 = new BattleUserInfo();
        bu1.setBattleId(123L);
        bu1.setUserId(u1);
        bu1.setIsObserver(false);

        BattleUserInfo bu2 = new BattleUserInfo();
        bu2.setBattleId(123L);
        bu2.setUserId(u2);
        bu2.setIsObserver(false);

        battle.getBattleUsers().put(u1, bu1);
        battle.getBattleUsers().put(u2, bu2);

        when(mgr.getUserBattleInfo(u1)).thenReturn(battle);
        when(mgr.getUserBattleInfo(u2)).thenReturn(battle);
        when(mgr.getUserNetInfo(u1)).thenReturn(null);
        when(mgr.getUserNetInfo(u2)).thenReturn(null);

        boolean ok1 = svc.selectRunePage(u1, 1);
        assertTrue(ok1);
        assertEquals(BattleState.SELECTING_RUNE, battle.getStatus(), "未全员选择前不应推进状态");

        boolean ok2 = svc.selectRunePage(u2, 2);
        assertTrue(ok2);
        assertEquals(BattleState.LOADING, battle.getStatus(), "全员选择后应推进到 LOADING");
        assertTrue(battle.getLoadingDeadline() > 0);
    }

    @Test
    @DisplayName("processBattleHeartbeat：SELECTING_RUNE 超时后进入 LOADING")
    void processBattleHeartbeatShouldAdvanceToLoadingWhenRuneTimeout() {
        BattleService svc = new BattleService();

        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        GateServerManager gateServerManager = mock(GateServerManager.class);

        setField(svc, "enhancedBattleSessionManager", mgr);
        setField(svc, "gateServerManager", gateServerManager);
        // 无容器场景：进程级单例由用例显式构造后注入（禁止手写单例/字段兜底）
        setField(svc, "battlePhaseDurations", new BattlePhaseDurationConfig());

        BattleInfo battle = new BattleInfo();
        battle.setBattleId(456L);
        battle.setStatus(BattleState.SELECTING_RUNE);
        battle.setSelectRuneDeadline(System.currentTimeMillis() - 1L);

        long u1 = 101L;
        BattleUserInfo bu1 = new BattleUserInfo();
        bu1.setBattleId(456L);
        bu1.setUserId(u1);
        bu1.setIsObserver(false);
        battle.getBattleUsers().put(u1, bu1);

        when(mgr.getAllBattleInfos()).thenReturn(java.util.List.of(battle));
        when(mgr.getUserNetInfo(u1)).thenReturn(null);
        BattleSession session = sessionStub();
        when(mgr.getBattleSession(456L)).thenReturn(session);

        svc.processBattleHeartbeat();

        assertEquals(BattleState.LOADING, battle.getStatus(), "超时后应推进到 LOADING");
        assertTrue(battle.getLoadingDeadline() > 0);
    }

    @Test
    @DisplayName("joinBattle：AskEnterBattle 自动推进到 SELECTING_HERO 后仍允许补位加入")
    void joinBattleShouldAllowSelectingHeroBootstrapOnAskEnter() {
        BattleService svc = new BattleService();

        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        GateServerManager gateServerManager = mock(GateServerManager.class);

        setField(svc, "enhancedBattleSessionManager", mgr);
        setField(svc, "gateServerManager", gateServerManager);

        BattleInfo battle = new BattleInfo();
        battle.setBattleId(321L);
        battle.setStatus(BattleState.SELECTING_HERO);

        when(mgr.getBattleInfo(321L)).thenReturn(battle);

        ArgumentCaptor<BattleUserInfo> userCaptor = ArgumentCaptor.forClass(BattleUserInfo.class);
        when(mgr.addPlayerToBattle(eq(321L), userCaptor.capture())).thenReturn(true);

        boolean joined = svc.joinBattle(321L, 1001L, "alice", 20001L);

        assertTrue(joined, "选人阶段应允许 AskEnterBattle 的补位加入");
        BattleUserInfo added = userCaptor.getValue();
        assertNotNull(added);
        assertEquals(321L, added.getBattleId());
        assertEquals(1001L, added.getUserId());
        assertEquals("alice", added.getNickname());
        assertEquals(20001, added.getCharacterId());
        assertTrue(added.getJoinTime() > 0L);
        assertFalse(added.getOffline());
        assertFalse(added.getReconnected());
        assertNull(added.getOfflineTime());
    }

    @Test
    @DisplayName("handlePlayerDisconnection：应保留 battle 成员并仅标记离线")
    void handlePlayerDisconnectionShouldKeepMembershipAndMarkOffline() {
        BattleService svc = new BattleService();

        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        GateServerManager gateServerManager = mock(GateServerManager.class);
        BattleSession session = mock(BattleSession.class);
        SightSystem sightSystem = mock(SightSystem.class);

        setField(svc, "enhancedBattleSessionManager", mgr);
        setField(svc, "gateServerManager", gateServerManager);

        BattleInfo battle = new BattleInfo();
        battle.setBattleId(654L);
        battle.setStatus(BattleState.IN_PROGRESS);

        long userId = 3001L;
        BattleUserInfo userInfo = new BattleUserInfo();
        userInfo.setBattleId(654L);
        userInfo.setUserId(userId);
        battle.getBattleUsers().put(userId, userInfo);

        when(mgr.getUserBattleInfo(userId)).thenReturn(battle);
        when(mgr.getBattleSession(654L)).thenReturn(session);
        when(session.getSightSystem()).thenReturn(sightSystem);

        svc.handlePlayerDisconnection(userId);

        assertSame(userInfo, battle.getBattleUsers().get(userId), "断线后不应移除 battle 成员关系");
        assertTrue(userInfo.getOffline());
        assertFalse(userInfo.getReconnected());
        assertNotNull(userInfo.getOfflineTime());
        verify(mgr).clearUserNetInfo(userId);
        verify(mgr, never()).removePlayerFromBattle(userId);
        verify(sightSystem).onPlayerDisconnected(userId);
    }

    @Test
    @DisplayName("markPlayerLoadComplete：observer 未加载时也不应阻塞进入 IN_PROGRESS")
    void markPlayerLoadCompleteShouldIgnoreObserver() {
        BattleService svc = new BattleService();

        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        GateServerManager gateServerManager = mock(GateServerManager.class);

        setField(svc, "enhancedBattleSessionManager", mgr);
        setField(svc, "gateServerManager", gateServerManager);

        BattleInfo battle = new BattleInfo();
        battle.setBattleId(789L);
        battle.setStatus(BattleState.LOADING);
        battle.setLoadingDeadline(System.currentTimeMillis() + 60_000L);

        long player = 101L;
        long observer = 202L;

        BattleUserInfo playerInfo = new BattleUserInfo();
        playerInfo.setBattleId(789L);
        playerInfo.setUserId(player);
        playerInfo.setIsObserver(false);

        BattleUserInfo observerInfo = new BattleUserInfo();
        observerInfo.setBattleId(789L);
        observerInfo.setUserId(observer);
        observerInfo.setIsObserver(true);
        observerInfo.setLoadComplete(false);

        battle.getBattleUsers().put(player, playerInfo);
        battle.getBattleUsers().put(observer, observerInfo);

        when(mgr.getUserBattleInfo(player)).thenReturn(battle);
        when(mgr.getUserNetInfo(player)).thenReturn(null);
        when(mgr.getUserNetInfo(observer)).thenReturn(null);

        svc.markPlayerLoadComplete(player);

        assertTrue(playerInfo.getLoadComplete());
        assertEquals(BattleState.IN_PROGRESS, battle.getStatus(), "observer 不应阻塞加载阶段推进");
    }

    @Test
    @DisplayName("processBattleHeartbeat：LOADING 的 allLoaded 判定应忽略 observer")
    void processBattleHeartbeatShouldIgnoreObserverWhenLoading() {
        BattleService svc = new BattleService();

        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        GateServerManager gateServerManager = mock(GateServerManager.class);

        setField(svc, "enhancedBattleSessionManager", mgr);
        setField(svc, "gateServerManager", gateServerManager);

        BattleInfo battle = new BattleInfo();
        battle.setBattleId(790L);
        battle.setStatus(BattleState.LOADING);
        battle.setLoadingDeadline(System.currentTimeMillis() + 60_000L);

        BattleUserInfo playerInfo = new BattleUserInfo();
        playerInfo.setBattleId(790L);
        playerInfo.setUserId(101L);
        playerInfo.setIsObserver(false);
        playerInfo.setLoadComplete(true);

        BattleUserInfo observerInfo = new BattleUserInfo();
        observerInfo.setBattleId(790L);
        observerInfo.setUserId(202L);
        observerInfo.setIsObserver(true);
        observerInfo.setLoadComplete(false);

        battle.getBattleUsers().put(101L, playerInfo);
        battle.getBattleUsers().put(202L, observerInfo);

        when(mgr.getAllBattleInfos()).thenReturn(java.util.List.of(battle));
        when(mgr.getUserNetInfo(101L)).thenReturn(null);
        when(mgr.getUserNetInfo(202L)).thenReturn(null);
        BattleSession session = sessionStub();
        when(mgr.getBattleSession(790L)).thenReturn(session);

        svc.processBattleHeartbeat();

        assertEquals(BattleState.IN_PROGRESS, battle.getStatus(), "observer 不应参与 LOADING 的 allLoaded 判定");
    }
}
