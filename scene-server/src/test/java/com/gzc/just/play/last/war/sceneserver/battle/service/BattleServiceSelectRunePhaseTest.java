package com.gzc.just.play.last.war.sceneserver.battle.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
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
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMathService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.UserNetInfoService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePhaseContextAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitTableDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.config.BattlePhaseDurationConfig;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.process.BattleService;
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.process.ImmediateCommandAnswer;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleInfoQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleStateQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleUserInfoQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessHeroQueryDao;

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
        BattleSession session = mock(BattleSession.class, RETURNS_DEEP_STUBS);
        doAnswer(inv -> {
            BattleCommand cmd = inv.getArgument(0);
            try {
                cmd.execute(session);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return true;
        }).when(session).offerCommand(any(), any(BattleCommand.class));
        return session;
    }

    @Test
    @DisplayName("selectRunePage：全员选完后从 SELECTING_RUNE 进入 LOADING")
    void selectRunePageShouldAdvanceToLoadingWhenAllSelected() {
        BattleService svc = new BattleService();

        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        GateServerManager gateServerManager = mock(GateServerManager.class);

        setField(svc, "enhancedBattleSessionManager", mgr);
        setField(svc, "heroServiceAccess", HeroServices.SERVICE);
        setField(svc, "battleValueFactoryAccess", BattleValueFactoryServices.DAO);
        setField(svc, "battleUserInfoAccess", BattleUserInfoServices.SERVICE);
        setField(svc, "battleInfoAccess", BattleInfoServices.SERVICE);
        setField(svc, "userNetInfoService", new UserNetInfoService());
        setField(svc, "gateServerManager", gateServerManager);
        setField(svc, "processBattleUserInfoQueryDao", new ProcessBattleUserInfoQueryDao());
        setField(svc, "processBattleStateQueryDao", new ProcessBattleStateQueryDao());
        setField(svc, "battleMathService", new BattleMathService(BattleValueFactoryServices.DAO));
        setField(svc, "processHeroQueryDao", new ProcessHeroQueryDao());
        setField(svc, "processBattleInfoQueryDao", new ProcessBattleInfoQueryDao());
        // 无容器场景：进程级单例由用例显式构造后注入（禁止手写单例/字段兜底）
        setField(svc, "battlePhaseDurations", new BattlePhaseDurationConfig());
        setField(svc, "processBattleUserInfoQueryDao", new ProcessBattleUserInfoQueryDao());
        setField(svc, "processBattleStateQueryDao", new ProcessBattleStateQueryDao());
        setField(svc, "battleMathService", new BattleMathService(BattleValueFactoryServices.DAO));
        setField(svc, "processHeroQueryDao", new ProcessHeroQueryDao());
        setField(svc, "processBattleInfoQueryDao", new ProcessBattleInfoQueryDao());

        BattleInfo battle = new BattleInfo();
        battle.setBattleId(123L);
        BattleInfoServices.SERVICE.setStatus(battle, BattleState.SELECTING_RUNE);
        battle.setSelectRuneDeadline(System.currentTimeMillis() + 60_000L);

        long u1 = 101L;
        long u2 = 202L;

        BattleUserInfo bu1 = new BattleUserInfo();
        bu1.setBattleId(123L);
        bu1.setUserId(u1);
        BattleUserInfoServices.SERVICE.setIsObserver(bu1, false);

        BattleUserInfo bu2 = new BattleUserInfo();
        bu2.setBattleId(123L);
        bu2.setUserId(u2);
        BattleUserInfoServices.SERVICE.setIsObserver(bu2, false);

        battle.getPlayerInfos().put(u1, bu1);
        battle.getPlayerInfos().put(u2, bu2);

        when(mgr.getUserBattleInfo(u1)).thenReturn(battle);
        when(mgr.getUserBattleInfo(u2)).thenReturn(battle);
        when(mgr.queryUserNetSnapshot(u1)).thenReturn(null);
        when(mgr.queryUserNetSnapshot(u2)).thenReturn(null);

        boolean ok1 = svc.selectRunePage(u1, 1);
        assertTrue(ok1);
        assertEquals(BattleState.SELECTING_RUNE, BattleInfoServices.SERVICE.getStatus(battle), "未全员选择前不应推进状态");

        boolean ok2 = svc.selectRunePage(u2, 2);
        assertTrue(ok2);
        assertEquals(BattleState.LOADING, BattleInfoServices.SERVICE.getStatus(battle), "全员选择后应推进到 LOADING");
        assertTrue(battle.getLoadingDeadline() > 0);
    }

    @Test
    @DisplayName("advanceBattlePhase：SELECTING_RUNE 超时后进入 LOADING")
    void advanceBattlePhaseShouldAdvanceToLoadingWhenRuneTimeout() {
        BattleService svc = new BattleService();

        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        GateServerManager gateServerManager = mock(GateServerManager.class);

        setField(svc, "enhancedBattleSessionManager", mgr);
        setField(svc, "heroServiceAccess", HeroServices.SERVICE);
        setField(svc, "battleValueFactoryAccess", BattleValueFactoryServices.DAO);
        setField(svc, "battleUserInfoAccess", BattleUserInfoServices.SERVICE);
        setField(svc, "battleInfoAccess", BattleInfoServices.SERVICE);
        setField(svc, "gateServerManager", gateServerManager);
        setField(svc, "processBattleUserInfoQueryDao", new ProcessBattleUserInfoQueryDao());
        setField(svc, "processBattleStateQueryDao", new ProcessBattleStateQueryDao());
        setField(svc, "battleMathService", new BattleMathService(BattleValueFactoryServices.DAO));
        setField(svc, "processHeroQueryDao", new ProcessHeroQueryDao());
        setField(svc, "processBattleInfoQueryDao", new ProcessBattleInfoQueryDao());
        // 无容器场景：进程级单例由用例显式构造后注入（禁止手写单例/字段兜底）
        setField(svc, "battlePhaseDurations", new BattlePhaseDurationConfig());
        setField(svc, "processBattleUserInfoQueryDao", new ProcessBattleUserInfoQueryDao());
        setField(svc, "processBattleStateQueryDao", new ProcessBattleStateQueryDao());
        setField(svc, "battleMathService", new BattleMathService(BattleValueFactoryServices.DAO));
        setField(svc, "processHeroQueryDao", new ProcessHeroQueryDao());
        setField(svc, "processBattleInfoQueryDao", new ProcessBattleInfoQueryDao());

        BattleInfo battle = new BattleInfo();
        battle.setBattleId(456L);
        BattleInfoServices.SERVICE.setStatus(battle, BattleState.SELECTING_RUNE);
        battle.setSelectRuneDeadline(System.currentTimeMillis() - 1L);

        long u1 = 101L;
        BattleUserInfo bu1 = new BattleUserInfo();
        bu1.setBattleId(456L);
        bu1.setUserId(u1);
        BattleUserInfoServices.SERVICE.setIsObserver(bu1, false);
        battle.getPlayerInfos().put(u1, bu1);

        when(mgr.queryUserNetSnapshot(u1)).thenReturn(null);
        BattleSession session = sessionStub();
        when(mgr.getBattleSession(456L)).thenReturn(session);

        svc.advanceBattlePhase(battle, System.currentTimeMillis(), null);

        assertEquals(BattleState.LOADING, BattleInfoServices.SERVICE.getStatus(battle), "超时后应推进到 LOADING");
        assertTrue(battle.getLoadingDeadline() > 0);
    }

    @Test
    @DisplayName("joinBattle：AskEnterBattle 自动推进到 SELECTING_HERO 后仍允许补位加入")
    void joinBattleShouldAllowSelectingHeroBootstrapOnAskEnter() {
        BattleService svc = new BattleService();

        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        GateServerManager gateServerManager = mock(GateServerManager.class);

        setField(svc, "enhancedBattleSessionManager", mgr);
        setField(svc, "heroServiceAccess", HeroServices.SERVICE);
        setField(svc, "battleValueFactoryAccess", BattleValueFactoryServices.DAO);
        setField(svc, "battleUserInfoAccess", BattleUserInfoServices.SERVICE);
        setField(svc, "battleInfoAccess", BattleInfoServices.SERVICE);
        setField(svc, "gateServerManager", gateServerManager);
        setField(svc, "processBattleUserInfoQueryDao", new ProcessBattleUserInfoQueryDao());
        setField(svc, "processBattleStateQueryDao", new ProcessBattleStateQueryDao());
        setField(svc, "battleMathService", new BattleMathService(BattleValueFactoryServices.DAO));
        setField(svc, "processHeroQueryDao", new ProcessHeroQueryDao());
        setField(svc, "processBattleInfoQueryDao", new ProcessBattleInfoQueryDao());

        BattleInfo battle = new BattleInfo();
        battle.setBattleId(321L);
        BattleInfoServices.SERVICE.setStatus(battle, BattleState.SELECTING_HERO);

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
        assertFalse(BattleUserInfoServices.SERVICE.getOffline(added));
        assertFalse(BattleUserInfoServices.SERVICE.getReconnected(added));
        assertNull(added.getOfflineTime());
    }

    @Test
    @DisplayName("handlePlayerDisconnection：应保留 battle 成员并仅标记离线")
    void handlePlayerDisconnectionShouldKeepMembershipAndMarkOffline() {
        BattleService svc = new BattleService();

        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        GateServerManager gateServerManager = mock(GateServerManager.class);
        BattlePhaseContextAccess context = mock(BattlePhaseContextAccess.class);
        lenient().when(context.gameUnitWriteAccess()).thenReturn(new GameUnitWriteDao(
            new SkillStateAccessImpl()));
        lenient().when(context.gameUnitTableAccess()).thenReturn(new GameUnitTableDao());

        setField(svc, "enhancedBattleSessionManager", mgr);
        setField(svc, "heroServiceAccess", HeroServices.SERVICE);
        setField(svc, "battleValueFactoryAccess", BattleValueFactoryServices.DAO);
        setField(svc, "battleUserInfoAccess", BattleUserInfoServices.SERVICE);
        setField(svc, "battleInfoAccess", BattleInfoServices.SERVICE);
        setField(svc, "gateServerManager", gateServerManager);
        setField(svc, "processBattleUserInfoQueryDao", new ProcessBattleUserInfoQueryDao());
        setField(svc, "processBattleStateQueryDao", new ProcessBattleStateQueryDao());
        setField(svc, "battleMathService", new BattleMathService(BattleValueFactoryServices.DAO));
        setField(svc, "processHeroQueryDao", new ProcessHeroQueryDao());
        setField(svc, "processBattleInfoQueryDao", new ProcessBattleInfoQueryDao());
        when(mgr.submitGlobalCommand(any())).thenAnswer(new ImmediateCommandAnswer());

        BattleInfo battle = new BattleInfo();
        battle.setBattleId(654L);
        BattleInfoServices.SERVICE.setStatus(battle, BattleState.IN_PROGRESS);

        long userId = 3001L;
        BattleUserInfo userInfo = new BattleUserInfo();
        userInfo.setBattleId(654L);
        userInfo.setUserId(userId);
        battle.getPlayerInfos().put(userId, userInfo);

        when(mgr.getUserBattleInfo(userId)).thenReturn(battle);
        svc.handlePlayerDisconnection(userId, context);

        assertSame(userInfo, battle.getPlayerInfos().get(userId), "断线后不应移除 battle 成员关系");
        assertTrue(BattleUserInfoServices.SERVICE.getOffline(userInfo));
        assertFalse(BattleUserInfoServices.SERVICE.getReconnected(userInfo));
        assertNotNull(userInfo.getOfflineTime());
        verify(mgr).clearUserNetInfoInOwnerThread(userId);
        verify(mgr, never()).removePlayerFromBattle(userId);
        verify(context).notifyPlayerDisconnected(userId);
    }

    @Test
    @DisplayName("markPlayerLoadComplete：observer 未加载时也不应阻塞进入 IN_PROGRESS")
    void markPlayerLoadCompleteShouldIgnoreObserver() {
        BattleService svc = new BattleService();

        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        GateServerManager gateServerManager = mock(GateServerManager.class);

        setField(svc, "enhancedBattleSessionManager", mgr);
        setField(svc, "heroServiceAccess", HeroServices.SERVICE);
        setField(svc, "battleValueFactoryAccess", BattleValueFactoryServices.DAO);
        setField(svc, "battleUserInfoAccess", BattleUserInfoServices.SERVICE);
        setField(svc, "battleInfoAccess", BattleInfoServices.SERVICE);
        setField(svc, "gateServerManager", gateServerManager);
        setField(svc, "processBattleUserInfoQueryDao", new ProcessBattleUserInfoQueryDao());
        setField(svc, "processBattleStateQueryDao", new ProcessBattleStateQueryDao());
        setField(svc, "battleMathService", new BattleMathService(BattleValueFactoryServices.DAO));
        setField(svc, "processHeroQueryDao", new ProcessHeroQueryDao());
        setField(svc, "processBattleInfoQueryDao", new ProcessBattleInfoQueryDao());

        BattleInfo battle = new BattleInfo();
        battle.setBattleId(789L);
        BattleInfoServices.SERVICE.setStatus(battle, BattleState.LOADING);
        BattleInfoServices.SERVICE.setLoadingDeadline(battle, System.currentTimeMillis() + 60_000L);

        long player = 101L;
        long observer = 202L;

        BattleUserInfo playerInfo = new BattleUserInfo();
        playerInfo.setBattleId(789L);
        playerInfo.setUserId(player);
        BattleUserInfoServices.SERVICE.setIsObserver(playerInfo, false);

        BattleUserInfo observerInfo = new BattleUserInfo();
        observerInfo.setBattleId(789L);
        observerInfo.setUserId(observer);
        BattleUserInfoServices.SERVICE.setIsObserver(observerInfo, true);
        observerInfo.setLoadComplete(false);

        battle.getPlayerInfos().put(player, playerInfo);
        battle.getPlayerInfos().put(observer, observerInfo);

        when(mgr.getUserBattleInfo(player)).thenReturn(battle);
        when(mgr.queryUserNetSnapshot(player)).thenReturn(null);
        when(mgr.queryUserNetSnapshot(observer)).thenReturn(null);

        svc.markPlayerLoadComplete(player, null);

        assertTrue(BattleUserInfoServices.SERVICE.getLoadComplete(playerInfo));
        assertEquals(BattleState.IN_PROGRESS, BattleInfoServices.SERVICE.getStatus(battle), "observer 不应阻塞加载阶段推进");
    }

    @Test
    @DisplayName("advanceBattlePhase：LOADING 的 allLoaded 判定应忽略 observer")
    void advanceBattlePhaseShouldIgnoreObserverWhenLoading() {
        BattleService svc = new BattleService();

        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        GateServerManager gateServerManager = mock(GateServerManager.class);

        setField(svc, "enhancedBattleSessionManager", mgr);
        setField(svc, "heroServiceAccess", HeroServices.SERVICE);
        setField(svc, "battleValueFactoryAccess", BattleValueFactoryServices.DAO);
        setField(svc, "battleUserInfoAccess", BattleUserInfoServices.SERVICE);
        setField(svc, "battleInfoAccess", BattleInfoServices.SERVICE);
        setField(svc, "gateServerManager", gateServerManager);
        setField(svc, "processBattleUserInfoQueryDao", new ProcessBattleUserInfoQueryDao());
        setField(svc, "processBattleStateQueryDao", new ProcessBattleStateQueryDao());
        setField(svc, "battleMathService", new BattleMathService(BattleValueFactoryServices.DAO));
        setField(svc, "processHeroQueryDao", new ProcessHeroQueryDao());
        setField(svc, "processBattleInfoQueryDao", new ProcessBattleInfoQueryDao());

        BattleInfo battle = new BattleInfo();
        battle.setBattleId(790L);
        BattleInfoServices.SERVICE.setStatus(battle, BattleState.LOADING);
        BattleInfoServices.SERVICE.setLoadingDeadline(battle, System.currentTimeMillis() + 60_000L);

        BattleUserInfo playerInfo = new BattleUserInfo();
        playerInfo.setBattleId(790L);
        playerInfo.setUserId(101L);
        BattleUserInfoServices.SERVICE.setIsObserver(playerInfo, false);
        playerInfo.setLoadComplete(true);

        BattleUserInfo observerInfo = new BattleUserInfo();
        observerInfo.setBattleId(790L);
        observerInfo.setUserId(202L);
        BattleUserInfoServices.SERVICE.setIsObserver(observerInfo, true);
        observerInfo.setLoadComplete(false);

        battle.getPlayerInfos().put(101L, playerInfo);
        battle.getPlayerInfos().put(202L, observerInfo);

        when(mgr.queryUserNetSnapshot(101L)).thenReturn(null);
        when(mgr.queryUserNetSnapshot(202L)).thenReturn(null);
        BattleSession session = sessionStub();
        when(mgr.getBattleSession(790L)).thenReturn(session);

        svc.advanceBattlePhase(battle, System.currentTimeMillis(), null);

        assertEquals(BattleState.IN_PROGRESS, BattleInfoServices.SERVICE.getStatus(battle),
            "observer 不应参与 LOADING 的 allLoaded 判定");
    }
}
