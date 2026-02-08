package com.gzc.just.play.last.war.sceneserver.battle.service;

import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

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

    @Test
    @DisplayName("selectRunePage：全员选完后从 SELECTING_RUNE 进入 LOADING")
    void selectRunePageShouldAdvanceToLoadingWhenAllSelected() {
        BattleService svc = new BattleService();

        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        GateServerManager gateServerManager = mock(GateServerManager.class);

        setField(svc, "enhancedBattleSessionManager", mgr);
        setField(svc, "gateServerManager", gateServerManager);

        BattleInfo battle = new BattleInfo();
        battle.setBattleId(123L);
        battle.setStatus(BattleInfo.BattleStatus.SELECTING_RUNE);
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
        assertEquals(BattleInfo.BattleStatus.SELECTING_RUNE, battle.getStatus(), "未全员选择前不应推进状态");

        boolean ok2 = svc.selectRunePage(u2, 2);
        assertTrue(ok2);
        assertEquals(BattleInfo.BattleStatus.LOADING, battle.getStatus(), "全员选择后应推进到 LOADING");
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

        BattleInfo battle = new BattleInfo();
        battle.setBattleId(456L);
        battle.setStatus(BattleInfo.BattleStatus.SELECTING_RUNE);
        battle.setSelectRuneDeadline(System.currentTimeMillis() - 1L);

        long u1 = 101L;
        BattleUserInfo bu1 = new BattleUserInfo();
        bu1.setBattleId(456L);
        bu1.setUserId(u1);
        bu1.setIsObserver(false);
        battle.getBattleUsers().put(u1, bu1);

        when(mgr.getAllBattleInfos()).thenReturn(java.util.List.of(battle));
        when(mgr.getUserNetInfo(u1)).thenReturn(null);

        svc.processBattleHeartbeat();

        assertEquals(BattleInfo.BattleStatus.LOADING, battle.getStatus(), "超时后应推进到 LOADING");
        assertTrue(battle.getLoadingDeadline() > 0);
    }
}
