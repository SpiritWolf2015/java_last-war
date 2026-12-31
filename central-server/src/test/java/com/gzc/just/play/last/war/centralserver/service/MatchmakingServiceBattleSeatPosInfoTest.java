package com.gzc.just.play.last.war.centralserver.service;

import static com.gzc.just.play.last.war.centralserver.ConnectionCallbackTestSupport.answerTrySendMsg;
import static com.gzc.just.play.last.war.centralserver.ConnectionCallbackTestSupport.immediateDispatchSink;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.gzc.just.play.last.war.centralserver.battle.BattleIdGenerator;
import com.gzc.just.play.last.war.centralserver.battle.BattleManager;
import com.gzc.just.play.last.war.centralserver.battle.model.AiRobotIdentity;
import com.gzc.just.play.last.war.centralserver.config.AiRobotNameCfgManager;
import com.gzc.just.play.last.war.centralserver.config.MapLogicCfgManager;
import com.gzc.just.play.last.war.centralserver.connection.CentralServerConnector;
import com.gzc.just.play.last.war.centralserver.connection.SceneServerRegistry;
import com.gzc.just.play.last.war.centralserver.hero.HeroOwnershipService;
import com.gzc.just.play.last.war.centralserver.match.mgr.MatchMgr;
import com.gzc.just.play.last.war.common.connection.ConnectionServerType;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;

/**
 * 战斗座位表（GSToGC.BattleSeatPosInfo，MsgId 9）移植回归。
 *
 * 对应 C++ CCSBattle::Start()（CSBattleMgr/CSBattle.cpp:91-130）：非房间类型战斗开始后，
 * 向每个真人玩家下发完整座位表（真人 seat 1..N + AI 补位），客户端据此建立
 * PlayerManager.LocalAccount——缺失时选英雄界面点击英雄会用 null key 查字典抛异常。
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("MatchmakingService：战斗座位表下发")
class MatchmakingServiceBattleSeatPosInfoTest {

    private static final long AI_ROBOT_GUID_BASE = 900_000_000L;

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
    @DisplayName("1 真人 + 5 AI 的座位表 SHALL 对齐 C++：pos/guid/nickname/ifmaster/ifready/gold")
    void seatInfoMatchesCppLayout() throws Exception {
        MatchmakingService service = new MatchmakingService();
        List<PlayerQueueInfo> players = new ArrayList<>();
        PlayerQueueInfo player = new PlayerQueueInfo();
        player.setPlayerId(10001L);
        player.setNsid(1001);
        player.setPlayerName("Nick_1");
        player.setLevel(7);
        player.setHeadId(3);
        player.setGold(888L);
        players.add(player);

        Map<Integer, Integer> aiRobots = new LinkedHashMap<>();
        for (int seat = 2; seat <= 6; seat++) {
            aiRobots.put(seat, 2);
        }

        AiRobotNameCfgManager cfgManager = new AiRobotNameCfgManager();
        cfgManager.init();
        java.util.Set<String> aiRobotNames = cfgManager.getAiRobotNameCheck();
        java.util.Set<Integer> aiHeadIds = new java.util.HashSet<>(cfgManager.getHeroHeadIds());
        java.util.Set<String> aiNames = new java.util.HashSet<>();
        GSToGC.BattleSeatPosInfo seatInfo = invokeBuild(service, players, aiRobots);

        assertEquals(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleSeatPosInfo, seatInfo.getMsgid());
        assertEquals(6, seatInfo.getPosinfoCount(), "真人 1 + AI 5 = 6 个座位");

        GSToGC.BattleSeatPosInfo.PosInfo real = seatInfo.getPosinfo(0);
        assertEquals(1, real.getPos(), "真人座位从 1 开始");
        assertEquals(10001L, real.getGuid());
        assertEquals("Nick_1", real.getNickname());
        assertEquals(3, real.getHeadid());
        assertEquals(888L, real.getGold());
        assertFalse(real.getIfmaster(), "C++ 固定 ifmaster=false");
        assertTrue(real.getIfready(), "C++ 固定 ifready=true");

        for (int i = 1; i < seatInfo.getPosinfoCount(); i++) {
            GSToGC.BattleSeatPosInfo.PosInfo ai = seatInfo.getPosinfo(i);
            int seat = i + 1;
            assertEquals(seat, ai.getPos());
            assertEquals(AI_ROBOT_GUID_BASE + seat, ai.getGuid(), "AI guid = 900000000 + 座位号");
            assertTrue(aiRobotNames.contains(ai.getNickname()),
                "AI 名字 SHALL 来自 C++ 中文名字表");
            assertTrue(aiHeadIds.contains(ai.getHeadid()), "AI 头像 SHALL 来自 HeadSelect 的 Atlas_Num");
            assertTrue(aiNames.add(ai.getNickname()), "同场 AI 名字 SHALL 不重复");
            assertEquals(0L, ai.getGold(), "C++ AI 条目 gold=0");
            assertTrue(ai.getIfready());
        }
    }

    @Test
    @DisplayName("座位表 SHALL 与下发到 SceneServer 的 CreateBattle 使用同一套 seat/guid")
    void seatMatchesCreateBattle() throws Exception {
        MatchmakingService service = new MatchmakingService();
        when(connector.getConnectionManager()).thenReturn(connectionManager);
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
        for (int i = 0; i < 2; i++) {
            PlayerQueueInfo p = new PlayerQueueInfo();
            p.setPlayerId(20000L + i);
            p.setNsid(2001 + i);
            p.setPlayerName("P" + (i + 1));
            p.setLevel(1);
            players.add(p);
        }
        Map<Integer, Integer> aiRobots = new LinkedHashMap<>();
        for (int seat = 3; seat <= 6; seat++) {
            aiRobots.put(seat, 2);
        }

        Map<Integer, AiRobotIdentity> aiIdentities = new AiRobotIdentityService(
            new AiRobotNameCfgManager(), new AiRobotIdentityFactoryDao()).assign(aiRobots);
        Method build = MatchmakingService.class.getDeclaredMethod(
            "buildBattleSeatPosInfo", List.class, Map.class, Map.class);
        build.setAccessible(true);
        GSToGC.BattleSeatPosInfo seatInfo =
            (GSToGC.BattleSeatPosInfo) build.invoke(service, players, aiRobots, aiIdentities);

        Method createBattle = MatchmakingService.class.getDeclaredMethod(
            "sendCreateBattleToScene", long.class, int.class, List.class, Map.class, Map.class,
            java.util.function.Consumer.class);
        createBattle.setAccessible(true);
        createBattle.invoke(service, 1L, 1001, players, aiRobots, aiIdentities,
            (java.util.function.Consumer<Boolean>) ok -> { });

        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        org.mockito.Mockito.verify(connectionManager).trySendMsg(
            eq(ConnectionServerType.SCENE_SERVER),
            eq(CSToSS.MsgId.eMsgToSSFromCS_CreateBattle_VALUE),
            captor.capture(), any());
        CSToSS.CreateBattle createBattleMsg = (CSToSS.CreateBattle) captor.getValue();

        assertEquals(createBattleMsg.getUserinfoCount(), seatInfo.getPosinfoCount(),
            "两条消息的参战单位数量 SHALL 一致");
        for (int i = 0; i < createBattleMsg.getUserinfoCount(); i++) {
            assertEquals(createBattleMsg.getUserinfo(i).getSeat(), seatInfo.getPosinfo(i).getPos(),
                "seat SHALL 与 CreateBattle 一致");
            assertEquals(createBattleMsg.getUserinfo(i).getGuid(), seatInfo.getPosinfo(i).getGuid(),
                "guid SHALL 与 CreateBattle 一致");
            assertEquals(createBattleMsg.getUserinfo(i).getNickName(), seatInfo.getPosinfo(i).getNickname(),
                "nickname SHALL 与 CreateBattle 一致");
        }
    }

    private static GSToGC.BattleSeatPosInfo invokeBuild(MatchmakingService service,
        List<PlayerQueueInfo> players,
        Map<Integer, Integer> aiRobots) throws Exception {
        AiRobotNameCfgManager cfgManager = new AiRobotNameCfgManager();
        cfgManager.init();
        Map<Integer, AiRobotIdentity> aiIdentities =
            new AiRobotIdentityService(cfgManager, new AiRobotIdentityFactoryDao()).assign(aiRobots);
        Method build = MatchmakingService.class.getDeclaredMethod(
            "buildBattleSeatPosInfo", List.class, Map.class, Map.class);
        build.setAccessible(true);
        return (GSToGC.BattleSeatPosInfo) build.invoke(service, players, aiRobots, aiIdentities);
    }
}
