package com.gzc.just.play.last.war.centralserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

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
import com.gzc.just.play.last.war.centralserver.config.SMapLogicCfg;
import com.gzc.just.play.last.war.centralserver.connection.CentralServerConnector;
import com.gzc.just.play.last.war.centralserver.connection.SceneServerRegistry;
import com.gzc.just.play.last.war.centralserver.hero.HeroOwnershipService;
import com.gzc.just.play.last.war.centralserver.user.BattleState;
import com.gzc.just.play.last.war.centralserver.user.BattleType;
import com.gzc.just.play.last.war.centralserver.user.model.User;
import com.gzc.just.play.last.war.common.connection.ConnectionServerType;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.cs.cstogs.CSToGS;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;

/**
 * 引导战建战服务的行为回归（Scenario S3 / S4 / S5）。
 *
 * <p> {@code NetUtils.sendMsg} 用 {@link MockedStatic} 拦截，既能捕获客户端下发又避免
 * 依赖真实 Netty channel；{@code CreateBattle} 下发经 {@code ServerConnectionManager.trySendMsg}
 * 的 {@link ArgumentCaptor} 捕获。真红破坏点见各用例注释。</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("引导战建战服务：校验链 / 两分支 / 下发（S3/S4/S5）")
class GuideBattleCreationServiceTest {

    private static final long USER_ID = 10001L;

    private static final int NSID = 1001;

    private static final int MAP_ID = 1001;

    private static final int SSID = 7;

    private static final int MSG_ID_ORDER_POST_TO_GC = 24581;

    @Mock
    private BattleManager battleManager;

    @Mock
    private UserStatusService userStatusService;

    @Mock
    private MapLogicCfgManager mapLogicCfgManager;

    @Mock
    private SceneServerRegistry sceneServerRegistry;

    @Mock
    private CentralServerConnector connector;

    @Mock
    private ServerConnectionManager connectionManager;

    @Mock
    private HeroOwnershipService heroOwnershipService;

    @Mock
    private ChannelHandlerContext gateCtx;

    @Mock
    private Channel channel;

    private BattleIdGenerator generator;

    private MockedStatic<NetUtils> netUtils;

    @BeforeEach
    void setUp() {
        netUtils = Mockito.mockStatic(NetUtils.class);
        generator = new BattleIdGenerator();
        when(gateCtx.channel()).thenReturn(channel);
        when(channel.isActive()).thenReturn(true);
        when(connector.getConnectionManager()).thenReturn(connectionManager);
        when(heroOwnershipService.ownedHeroIds(anyLong())).thenReturn(List.of(101));
        when(sceneServerRegistry.findChannel(anyInt())).thenReturn(null);
    }

    @AfterEach
    void tearDown() {
        netUtils.close();
    }

    @Test
    @DisplayName("S3 校验链 SHALL 逐项拒绝、不发号、不下发 CreateBattle，并回 AskRet(8240)")
    void s3_validationChainShallRejectAndReplyAskRet() throws Exception {
        GuideBattleCreationService service = buildService();
        SMapLogicCfg cfg = newCfg();

        // 1) 非法 mapId
        when(mapLogicCfgManager.getMapLogicCfg(anyInt())).thenReturn(null);
        service.create(USER_ID, NSID, MAP_ID, 1, gateCtx);
        assertEquals(0L, generator.current(), "非法 mapId SHALL NOT 发号");

        // 2) 玩家不存在
        when(mapLogicCfgManager.getMapLogicCfg(anyInt())).thenReturn(cfg);
        when(userStatusService.getUserInfoObject(anyLong())).thenReturn(null);
        service.create(USER_ID, NSID, MAP_ID, 1, gateCtx);
        assertEquals(0L, generator.current(), "玩家不存在 SHALL NOT 发号");

        // 3) 已在战（真红：删掉 getBattleId() > 0 校验，本断言 SHALL FAIL）
        User inBattle = newUser();
        inBattle.getBattleInfo().changeBattleId(999L);
        when(userStatusService.getUserInfoObject(anyLong())).thenReturn(inBattle);
        service.create(USER_ID, NSID, MAP_ID, 1, gateCtx);
        assertEquals(0L, generator.current(), "已在战 SHALL NOT 发号");

        // 4) 无可用 SceneServer
        when(userStatusService.getUserInfoObject(anyLong())).thenReturn(newUser());
        when(sceneServerRegistry.selectLeastLoadedSsid()).thenReturn(null);
        service.create(USER_ID, NSID, MAP_ID, 1, gateCtx);
        assertEquals(0L, generator.current(), "无可用 SS SHALL NOT 发号");

        // 5) 战斗类型非 Free
        when(sceneServerRegistry.selectLeastLoadedSsid()).thenReturn(SSID);
        User nonFree = newUser();
        nonFree.getBattleInfo().changeTypeWithState(BattleType.Match, BattleState.Wait);
        when(userStatusService.getUserInfoObject(anyLong())).thenReturn(nonFree);
        service.create(USER_ID, NSID, MAP_ID, 1, gateCtx);
        assertEquals(0L, generator.current(), "非 Free SHALL NOT 发号");

        // 6) ntype=other
        when(userStatusService.getUserInfoObject(anyLong())).thenReturn(newUser());
        service.create(USER_ID, NSID, MAP_ID, 3, gateCtx);
        assertEquals(0L, generator.current(), "非法 ntype SHALL NOT 发号");

        verify(connectionManager, never()).trySendMsg(any(), anyInt(), any());
        verify(battleManager, never()).registerSceneBattle(anyLong(), any(), anyInt(), anyInt(), any(), any());

        ArgumentCaptor<Object> orders = ArgumentCaptor.forClass(Object.class);
        netUtils.verify(() -> NetUtils.sendMsg(any(Channel.class), eq(MSG_ID_ORDER_POST_TO_GC),
            orders.capture()), times(6));
        for (Object sent : orders.getAllValues()) {
            CSToGS.OrderPostToGC order = (CSToGS.OrderPostToGC) sent;
            assertEquals(GSToGC.MsgID.eMsgToGCFromGS_GCAskRet_VALUE, order.getOthermsgid(),
                "拒绝 SHALL 回 AskRet");
            GSToGC.AskRet askRet = GSToGC.AskRet.parseFrom(order.getOthermsg());
            assertEquals(8240, askRet.getAskid(), "AskRet.askid SHALL 为 8240");
        }
    }

    @Test
    @DisplayName("S4 First/Second SHALL 带 Guide1/Guide2 且 Guide2 按 PlayerModel 补 AI（真红：改错 battletype 或漏补 AI）")
    void s4_firstAndSecondShallBuildGuide1Guide2WithAiFill() throws Exception {
        GuideBattleCreationService service = buildService();
        when(mapLogicCfgManager.getMapLogicCfg(anyInt())).thenReturn(newCfg());
        when(sceneServerRegistry.selectLeastLoadedSsid()).thenReturn(SSID);
        when(connectionManager.trySendMsg(eq(ConnectionServerType.SCENE_SERVER), anyInt(), any()))
            .thenReturn(true);

        when(userStatusService.getUserInfoObject(anyLong())).thenReturn(newUser());
        service.create(USER_ID, NSID, MAP_ID, 1, gateCtx);
        when(userStatusService.getUserInfoObject(anyLong())).thenReturn(newUser());
        service.create(USER_ID, NSID, MAP_ID, 2, gateCtx);

        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(connectionManager, times(2)).trySendMsg(
            eq(ConnectionServerType.SCENE_SERVER),
            eq(CSToSS.MsgId.eMsgToSSFromCS_CreateBattle_VALUE),
            captor.capture());
        CSToSS.CreateBattle first = (CSToSS.CreateBattle) captor.getAllValues().get(0);
        CSToSS.CreateBattle second = (CSToSS.CreateBattle) captor.getAllValues().get(1);

        assertEquals(CSToSS.CreateBattle.BattleType.eBattleType_Guide1, first.getBattletype(),
            "First SHALL 下发 Guide1");
        assertEquals(1, first.getUserinfoCount(), "Guide1 SHALL 单人无 AI");
        assertEquals(0, first.getAiRobotListCount(), "Guide1 SHALL 无 AI 列表");

        assertEquals(CSToSS.CreateBattle.BattleType.eBattleType_Guide2, second.getBattletype(),
            "Second SHALL 下发 Guide2");
        // PlayerModel=[1,2]：i=1 真人占 1 座不补；i=2 补 seat=2、4，阵营=2
        assertEquals(3, second.getUserinfoCount(), "真人 1 + AI 2 = 3 个参战单位");
        assertEquals(2, second.getAiRobotListCount(), "Guide2 SHALL 补 2 个 AI");
        assertEquals(2, second.getAiRobotList(0).getSeat());
        assertEquals(2, second.getAiRobotList(0).getAitype());
        assertEquals(4, second.getAiRobotList(1).getSeat());
        assertEquals(2, second.getAiRobotList(1).getAitype());
        assertTrue(second.getUserinfo(1).getIfAiRobot(), "AI 条目 SHALL 标 ifAiRobot=true");

        verify(battleManager).setBattleType(eq(1L), eq(BattleType.Guide1));
        verify(battleManager).setBattleType(eq(2L), eq(BattleType.Guide2));
    }

    @Test
    @DisplayName("S5 CreateBattle / BattleBaseInfo / BattleSeatPosInfo / 状态推进 SHALL 对齐 C++ Start（真红：删座位表下发）")
    void s5_createBattleShallCarryGuideTypeAndNotifyClient() throws Exception {
        GuideBattleCreationService service = buildService();
        when(mapLogicCfgManager.getMapLogicCfg(anyInt())).thenReturn(newCfg());
        when(sceneServerRegistry.selectLeastLoadedSsid()).thenReturn(SSID);
        when(userStatusService.getUserInfoObject(anyLong())).thenReturn(newUser());
        when(connectionManager.trySendMsg(eq(ConnectionServerType.SCENE_SERVER), anyInt(), any()))
            .thenReturn(true);

        service.create(USER_ID, NSID, MAP_ID, 1, gateCtx);

        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(connectionManager, atLeastOnce()).trySendMsg(
            eq(ConnectionServerType.SCENE_SERVER),
            eq(CSToSS.MsgId.eMsgToSSFromCS_CreateBattle_VALUE),
            captor.capture());
        CSToSS.CreateBattle createBattle = (CSToSS.CreateBattle) captor.getValue();
        assertEquals(1L, createBattle.getBattleid());
        assertEquals(MAP_ID, createBattle.getMapid());
        assertEquals(CSToSS.CreateBattle.BattleType.eBattleType_Guide1, createBattle.getBattletype());
        assertEquals(1, createBattle.getUserinfoCount());
        CSToSS.CreateBattle.CreateBattleUserInfo real = createBattle.getUserinfo(0);
        assertEquals(1, real.getSeat());
        assertEquals(USER_ID, real.getGuid());
        assertEquals(1, real.getUsernetinfo().getN32GSID());
        assertEquals(NSID, real.getUsernetinfo().getN32GCNSID());
        assertTrue(real.getCanUseHeroListList().contains(101), "真人条目 SHALL 携带可选英雄");

        verify(battleManager).markPlayersAsync(eq(1L), any());
        verify(battleManager).registerSceneBattle(eq(1L), any(), eq(MAP_ID), eq(1), any(), eq(SSID));
        verify(battleManager).setBattleType(eq(1L), eq(BattleType.Guide1));
        verify(sceneServerRegistry).addBattleNum(eq(SSID), eq(1));

        ArgumentCaptor<Object> orders = ArgumentCaptor.forClass(Object.class);
        netUtils.verify(() -> NetUtils.sendMsg(any(Channel.class), eq(MSG_ID_ORDER_POST_TO_GC),
            orders.capture()), times(2));
        int baseInfoCount = 0;
        int seatInfoCount = 0;
        for (Object sent : orders.getAllValues()) {
            CSToGS.OrderPostToGC order = (CSToGS.OrderPostToGC) sent;
            if (order.getOthermsgid() == GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleBaseInfo_VALUE) {
                baseInfoCount++;
                GSToGC.BattleBaseInfo base = GSToGC.BattleBaseInfo.parseFrom(order.getOthermsg());
                assertEquals(1L, base.getBattleid());
                assertEquals(MAP_ID, base.getMapid());
            }
            if (order.getOthermsgid() == GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleSeatPosInfo_VALUE) {
                seatInfoCount++;
                GSToGC.BattleSeatPosInfo seat = GSToGC.BattleSeatPosInfo.parseFrom(order.getOthermsg());
                assertEquals(1, seat.getPosinfoCount());
                assertEquals(1, seat.getPosinfo(0).getPos());
                assertEquals(USER_ID, seat.getPosinfo(0).getGuid());
            }
        }
        assertEquals(1, baseInfoCount, "SHALL 下发一份 BattleBaseInfo");
        assertEquals(1, seatInfoCount, "SHALL 下发一份 BattleSeatPosInfo");
    }

    private GuideBattleCreationService buildService() {
        GuideBattleCreationService service = new GuideBattleCreationService();
        AiRobotNameCfgManager aiRobotNameCfgManager = new AiRobotNameCfgManager();
        aiRobotNameCfgManager.init();
        service.configure(battleManager, generator, userStatusService, mapLogicCfgManager,
            new AiRobotIdentityService(aiRobotNameCfgManager), sceneServerRegistry, connector,
            heroOwnershipService, 1);
        return service;
    }

    private static SMapLogicCfg newCfg() {
        SMapLogicCfg cfg = new SMapLogicCfg();
        cfg.setMapId(MAP_ID);
        cfg.setSeatCount(3);
        cfg.setPlayerModel(List.of(1, 2));
        return cfg;
    }

    private static User newUser() {
        User user = new User();
        user.setUserId(USER_ID);
        user.setNickname("GuidePlayer");
        user.setHeadId(3);
        user.setGold(888L);
        return user;
    }
}
