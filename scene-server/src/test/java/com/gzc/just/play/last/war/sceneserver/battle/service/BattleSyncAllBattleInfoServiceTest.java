package com.gzc.just.play.last.war.sceneserver.battle.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.gzc.just.play.last.war.common.connection.ConnectionServerType;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoServices;
import com.gzc.just.play.last.war.sceneserver.process.BattleSyncAllBattleInfoService;
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;

@ExtendWith(MockitoExtension.class)
@DisplayName("BattleSyncAllBattleInfoService：SS 侧对账上报口径")
class BattleSyncAllBattleInfoServiceTest {

    @Mock
    private ServerConnectionManager connectionManager;

    @Mock
    private EnhancedBattleSessionManager enhancedBattleSessionManager;

    private BattleSyncAllBattleInfoService service;

    @BeforeEach
    void setUp() {
        service = new BattleSyncAllBattleInfoService(BattleInfoServices.SERVICE);
        inject(service, "serverConnectionManager", connectionManager);
        inject(service, "enhancedBattleSessionManager", enhancedBattleSessionManager);
    }

    @Test
    @DisplayName("playbattle 只含进行中战斗，maxbattleid 取全部战斗最大值")
    void playBattleOnlyPlayingMaxBattleIdFromAll() {
        BattleInfo playing = battle(7L, BattleState.IN_PROGRESS);
        BattleInfo finished = battle(42L, BattleState.FINISHED);
        BattleInfo selecting = battle(9L, BattleState.SELECTING_HERO);
        when(enhancedBattleSessionManager.getAllBattleInfos()).thenReturn(List.of(playing, finished, selecting));
        doAnswer(inv -> {
            java.util.function.Consumer<Boolean> cb = inv.getArgument(3);
            cb.accept(true);
            return null;
        }).when(connectionManager).trySendMsg(eq(ConnectionServerType.CENTRAL_SERVER), anyInt(), any(), any());

        service.reportToCentral();

        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(connectionManager).trySendMsg(
            eq(ConnectionServerType.CENTRAL_SERVER),
            eq(SSToCS.MsgID.eMsgToCSFromSS_AllBattleInfo_VALUE),
            captor.capture(), any());

        SSToCS.SyncAllBattleInfo msg = (SSToCS.SyncAllBattleInfo) captor.getValue();
        assertEquals(List.of(7L), msg.getPlaybattleList(), "只上报进行中的战斗");
        assertEquals(42L, msg.getMaxbattleid(), "maxbattleid 取全部战斗最大值（含已结束）");
    }

    @Test
    @DisplayName("无战斗时 maxbattleid 为 0 且仍上报")
    void emptyBattleTableStillReports() {
        when(enhancedBattleSessionManager.getAllBattleInfos()).thenReturn(List.of());
        doAnswer(inv -> {
            java.util.function.Consumer<Boolean> cb = inv.getArgument(3);
            cb.accept(true);
            return null;
        }).when(connectionManager).trySendMsg(eq(ConnectionServerType.CENTRAL_SERVER), anyInt(), any(), any());

        service.reportToCentral();

        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(connectionManager).trySendMsg(
                eq(ConnectionServerType.CENTRAL_SERVER),
                eq(SSToCS.MsgID.eMsgToCSFromSS_AllBattleInfo_VALUE),
                captor.capture(), any());

        SSToCS.SyncAllBattleInfo msg = (SSToCS.SyncAllBattleInfo) captor.getValue();
        assertEquals(0, msg.getPlaybattleCount());
        assertEquals(0L, msg.getMaxbattleid());
    }

    private static BattleInfo battle(long battleId, BattleState state) {
        BattleInfo battle = new BattleInfo();
        battle.setBattleId(battleId);
        BattleInfoServices.SERVICE.setStatus(battle, state);
        return battle;
    }

    private static void inject(Object target, String fieldName, Object value) {
        try {
            Field f = target.getClass().getDeclaredField(fieldName);
            f.setAccessible(true);
            f.set(target, value);
        } catch (Exception e) {
            throw new RuntimeException("Failed to inject field: " + fieldName, e);
        }
    }
}
