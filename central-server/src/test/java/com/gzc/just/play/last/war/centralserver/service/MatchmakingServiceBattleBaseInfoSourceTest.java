package com.gzc.just.play.last.war.centralserver.service;

import static com.gzc.just.play.last.war.centralserver.ConnectionCallbackTestSupport.answerServerConfig;
import static com.gzc.just.play.last.war.centralserver.ConnectionCallbackTestSupport.answerTrySendMsg;
import static com.gzc.just.play.last.war.centralserver.ConnectionCallbackTestSupport.immediateDispatchSink;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.when;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.gzc.just.play.last.war.centralserver.battle.BattleIdGenerator;
import com.gzc.just.play.last.war.centralserver.battle.BattleManager;
import com.gzc.just.play.last.war.centralserver.config.AiRobotNameCfgManager;
import com.gzc.just.play.last.war.centralserver.config.MapLogicCfgManager;
import com.gzc.just.play.last.war.centralserver.connection.CentralServerConnector;
import com.gzc.just.play.last.war.centralserver.connection.SceneServerRegistry;
import com.gzc.just.play.last.war.centralserver.hero.HeroOwnershipService;
import com.gzc.just.play.last.war.centralserver.match.mgr.MatchMgr;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.cs.cstogs.CSToGS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;

/**
 * BattleBaseInfo(8) 唯一来源回归（对齐 C++ 建战时序）。
 *
 * <p> C++ CCSBattle::Start()（CSBattle.cpp:123-180）只发 MsgId 9，MsgId 8 由 SS 建战成功后发
 * （SSBattleMgr_CSMsg.cpp:268-276）。CS 提前发 msg 8 会让客户端在 netinfo 登记前
 * AskEnterBattle 而被回 AskRet(2)，只能靠 254ms 后重试覆盖。{@code NetUtils.sendMsg} 用
 * {@link MockedStatic} 拦截以捕获客户端下行，不依赖真实 Netty channel。</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("MatchmakingService：BattleBaseInfo 只由 SS 下发")
class MatchmakingServiceBattleBaseInfoSourceTest {

    private static final int MSG_ID_ORDER_POST_TO_GC = 24581;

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

    @Mock
    private ChannelHandlerContext gateCtx;

    @Mock
    private Channel channel;

    private MockedStatic<NetUtils> netUtils;

    @BeforeEach
    void setUp() {
        netUtils = Mockito.mockStatic(NetUtils.class);
        when(gateCtx.channel()).thenReturn(channel);
        when(channel.isActive()).thenReturn(true);
        when(connector.getConnectionManager()).thenReturn(connectionManager);
        answerServerConfig(connectionManager, true);
        answerTrySendMsg(connectionManager, true);
        when(heroOwnershipService.ownedHeroIds(anyLong())).thenReturn(List.of());
    }

    @AfterEach
    void tearDown() {
        netUtils.close();
    }

    @Test
    @DisplayName("createBattle SHALL NOT 下发 NotifyBattleBaseInfo(8)，SHALL 仍下发 NotifyBattleSeatPosInfo(9)")
    void createBattleShallNotSendBattleBaseInfo() throws Exception {
        MatchmakingService service = new MatchmakingService();
        AiRobotNameCfgManager aiRobotNameCfgManager = new AiRobotNameCfgManager();
        aiRobotNameCfgManager.init();
        service.configure(battleManager, new BattleIdGenerator(), userStatusService, mapLogicCfgManager,
            new AiRobotIdentityService(aiRobotNameCfgManager, new AiRobotIdentityFactoryDao()), matchMgr, connector,
            new SceneServerRegistry(), heroOwnershipService, 1);
        service.configureCommandSink(immediateDispatchSink());

        List<PlayerQueueInfo> players = new ArrayList<>();
        PlayerQueueInfo player = new PlayerQueueInfo();
        player.setPlayerId(10001L);
        player.setNsid(1023);
        player.setPlayerName("P1");
        player.setLevel(1);
        player.setMapId(1001);
        player.setGrpId(1);
        player.setGateCtx(gateCtx);
        players.add(player);

        Map<Integer, Integer> aiRobots = new LinkedHashMap<>();
        for (int seat = 2; seat <= 6; seat++) {
            aiRobots.put(seat, 2);
        }

        Method createBattle = MatchmakingService.class.getDeclaredMethod(
            "createBattle", List.class, int.class, Map.class);
        createBattle.setAccessible(true);
        createBattle.invoke(service, players, 1001, aiRobots);

        ArgumentCaptor<Object> orders = ArgumentCaptor.forClass(Object.class);
        netUtils.verify(() -> NetUtils.sendMsg(any(Channel.class), eq(MSG_ID_ORDER_POST_TO_GC),
            orders.capture()), atLeastOnce());

        int seatInfoCount = 0;
        for (Object sent : orders.getAllValues()) {
            CSToGS.OrderPostToGC order = (CSToGS.OrderPostToGC) sent;
            assertTrue(order.getOthermsgid() != GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleBaseInfo_VALUE,
                "CS SHALL NOT 下发 BattleBaseInfo(8)：客户端会在 netinfo 登记前 AskEnterBattle");
            if (order.getOthermsgid() == GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleSeatPosInfo_VALUE) {
                seatInfoCount++;
                GSToGC.BattleSeatPosInfo seatInfo = GSToGC.BattleSeatPosInfo.parseFrom(order.getOthermsg());
                assertEquals(6, seatInfo.getPosinfoCount(), "座位表 SHALL 仍含真人 + 5 个 AI");
                assertEquals(1023, order.getUsernetinfo(0).getGcnid(), "座位表 SHALL 定向发给该 nsid");
            }
        }
        assertEquals(1, seatInfoCount, "createBattle SHALL 仍逐玩家下发一次 MsgId 9");
    }
}
