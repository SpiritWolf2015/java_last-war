package com.gzc.just.play.last.war.centralserver.service;

import static com.gzc.just.play.last.war.centralserver.ConnectionCallbackTestSupport.answerServerConfig;
import static com.gzc.just.play.last.war.centralserver.ConnectionCallbackTestSupport.answerTrySendMsg;
import static com.gzc.just.play.last.war.centralserver.ConnectionCallbackTestSupport.immediateDispatchSink;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import com.gzc.just.play.last.war.centralserver.battle.BattleManager;
import com.gzc.just.play.last.war.centralserver.config.AiRobotNameCfgManager;
import com.gzc.just.play.last.war.centralserver.config.MapLogicCfgManager;
import com.gzc.just.play.last.war.centralserver.connection.CentralServerConnector;
import com.gzc.just.play.last.war.centralserver.connection.SceneServerRegistry;
import com.gzc.just.play.last.war.centralserver.hero.HeroOwnershipService;
import com.gzc.just.play.last.war.centralserver.match.mgr.MatchMgr;
import com.gzc.just.play.last.war.common.connection.ConnectionServerType;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;

@ExtendWith(MockitoExtension.class)
@DisplayName("MatchmakingService：匹配达成后的建战前置条件")
class MatchmakingServiceCreateBattleTest {

    @Mock
    private CentralServerConnector connector;

    @Mock
    private ServerConnectionManager connectionManager;

    @Mock
    private BattleManager battleManager;

    @Mock
    private UserStatusService userStatusService;

    @Mock
    private MapLogicCfgManager mapLogicCfgManager;

    @Mock
    private MatchMgr matchMgr;

    @Mock
    private HeroOwnershipService heroOwnershipService;

    @Test
    @DisplayName("1 名真人 + AI 补位 SHALL 照常建战（C++ 无真人数量门槛）")
    void singlePlayerWithAiRobotsCreatesBattle() throws Exception {
        MatchmakingService service = new MatchmakingService();
        when(connector.getConnectionManager()).thenReturn(connectionManager);
        answerServerConfig(connectionManager, true);
        answerTrySendMsg(connectionManager, true);
        when(heroOwnershipService.ownedHeroIds(anyLong())).thenReturn(List.of());

        // 由启动壳显式注入全部进程级依赖（activate-battle-full-chain 接线后不再允许 null 短路）。
        AiRobotNameCfgManager aiRobotNameCfgManager = new AiRobotNameCfgManager();
        aiRobotNameCfgManager.init();
        service.configure(battleManager, new BattleIdGenerator(), userStatusService, mapLogicCfgManager,
            new AiRobotIdentityService(aiRobotNameCfgManager, new AiRobotIdentityFactoryDao()), matchMgr, connector,
            new SceneServerRegistry(), heroOwnershipService, 1);
        service.configureCommandSink(immediateDispatchSink());

        List<PlayerQueueInfo> players = new ArrayList<>();
        PlayerQueueInfo player = new PlayerQueueInfo();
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

        createBattle.invoke(service, players, 1001, aiRobots);

        verify(connectionManager).trySendMsg(eq(ConnectionServerType.SCENE_SERVER), anyInt(), any(), any());
    }
}
