package com.gzc.just.play.last.war.centralserver.service;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.gzc.just.play.last.war.centralserver.battle.BattleIdGenerator;
import com.gzc.just.play.last.war.centralserver.connection.CentralServerConnector;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;

@ExtendWith(MockitoExtension.class)
@DisplayName("MatchmakingService：匹配达成后的建战前置条件")
class MatchmakingServiceCreateBattleTest {

    @Mock
    private CentralServerConnector connector;

    @Mock
    private ServerConnectionManager connectionManager;

    private static void inject(Object target, String fieldName, Object value) {
        try {
            Field f = target.getClass().getDeclaredField(fieldName);
            f.setAccessible(true);
            f.set(target, value);
        } catch (Exception e) {
            throw new RuntimeException("Failed to inject field: " + fieldName, e);
        }
    }

    @Test
    @DisplayName("1 名真人 + AI 补位 SHALL 照常建战（C++ 无真人数量门槛）")
    void singlePlayerWithAiRobotsCreatesBattle() throws Exception {
        MatchmakingService service = new MatchmakingService();
        inject(service, "centralServerConnector", connector);
        inject(service, "battleIdGenerator", new BattleIdGenerator());
        when(connector.getConnectionManager()).thenReturn(connectionManager);
        when(connectionManager.hasServerConfig(ServerConnectionManager.ServerType.SCENE_SERVER)).thenReturn(true);
        when(connectionManager.trySendMsg(eq(ServerConnectionManager.ServerType.SCENE_SERVER), anyInt(), any()))
                .thenReturn(true);

        List<MatchmakingService.PlayerQueueInfo> players = new ArrayList<>();
        MatchmakingService.PlayerQueueInfo player = new MatchmakingService.PlayerQueueInfo();
        player.setPlayerId(10001L);
        player.setNsid(1001);
        player.setPlayerName("P1");
        player.setLevel(1);
        player.setMapId(1001);
        player.setGrpId(1);
        players.add(player);

        Map<Integer, Integer> aiRobots = new LinkedHashMap<>();
        for (int seat = 2; seat <= 6; seat++) {
            aiRobots.put(seat, 2);
        }

        Method createBattle = MatchmakingService.class.getDeclaredMethod(
                "createBattle", List.class, int.class, Map.class);
        createBattle.setAccessible(true);

        boolean ok = (boolean) createBattle.invoke(service, players, 1001, aiRobots);

        assertTrue(ok, "1 名真人 + 5 个 AI 补位应照常建战");
    }
}
