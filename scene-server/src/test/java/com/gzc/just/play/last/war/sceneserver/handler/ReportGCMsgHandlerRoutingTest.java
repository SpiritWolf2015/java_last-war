package com.gzc.just.play.last.war.sceneserver.handler;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.gzc.just.play.last.war.common.compat.ReflectionTestUtils;
import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.protobuf.gs.gstoss.GSToSS;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerInfo;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.process.ImmediateCommandAnswer;

@ExtendWith(MockitoExtension.class)
@DisplayName("ReportGCMsgHandler Gate 转发路由")
class ReportGCMsgHandlerRoutingTest {

    private static final int GSID = 7;

    private static final int NSID = 88;

    private static final long USER_GUID = 10001L;

    @Mock
    private EnhancedBattleSessionManager enhancedBattleSessionManager;

    @Mock
    private GateServerManager gateServerManager;

    @Mock
    private ChannelHandlerContext ctx;

    @Mock
    private Channel channel;

    private ReportGCMsgHandler handler;

    @BeforeEach
    void setUp() {
        ReportGCMsgHandler reportHandler = new ReportGCMsgHandler();
        handler = reportHandler;
        ReflectionTestUtils.setField(reportHandler, "enhancedBattleSessionManager", enhancedBattleSessionManager);
        ReflectionTestUtils.setField(reportHandler, "gateServerManager", gateServerManager);
        when(enhancedBattleSessionManager.submitGlobalCommand(
            org.mockito.ArgumentMatchers.any())).thenAnswer(new ImmediateCommandAnswer());

        GateServerInfo gateServerInfo = new GateServerInfo();
        gateServerInfo.setServerId(GSID);

        when(ctx.channel()).thenReturn(channel);
        when(gateServerManager.getGateServerByChannel(channel)).thenReturn(gateServerInfo);
        when(enhancedBattleSessionManager.resolveGuidByNetInfo(GSID, NSID)).thenReturn(USER_GUID);
        when(enhancedBattleSessionManager.submitPlayerMessageByUser(eq(USER_GUID),
            org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.any(byte[].class), same(ctx)))
            .thenReturn(true);
    }

    @Test
    @DisplayName("AskMoveDir 应从 Gate 入口转发到 battle 会话")
    void shouldForwardAskMoveDir() throws Exception {
        GCToSS.MoveDir msg = GCToSS.MoveDir.newBuilder()
            .setDir(GCToSS.Dir.newBuilder().setX(3.0f).setZ(4.0f).build())
            .build();

        assertForwarded(msg.toByteArray(),
            GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMoveDir_VALUE,
            GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMoveDir_VALUE);
    }

    @Test
    @DisplayName("AskLockTarget 应从 Gate 入口转发到 battle 会话")
    void shouldForwardAskLockTarget() throws Exception {
        GCToSS.LockTar msg = GCToSS.LockTar.newBuilder()
            .setGuid(90001L)
            .build();

        assertForwarded(msg.toByteArray(),
            GCToSS.MsgNum.eMsgToGSToSSFromGC_AskLockTarget_VALUE,
            GCToSS.MsgNum.eMsgToGSToSSFromGC_AskLockTarget_VALUE);
    }

    @Test
    @DisplayName("AskSelectRunePage 应从 Gate 入口转发到 battle 会话")
    void shouldForwardAskSelectRunePage() throws Exception {
        GCToSS.SelectRunePage msg = GCToSS.SelectRunePage.newBuilder()
            .setPageindex(2)
            .build();

        assertForwarded(msg.toByteArray(),
            GCToSS.MsgNum.eMsgToGSToSSFromGC_AskSelectRunePage_VALUE,
            GCToSS.MsgNum.eMsgToGSToSSFromGC_AskSelectRunePage_VALUE);
    }

    @Test
    @DisplayName("ReportLoadBattleComplete 应从 Gate 入口转发到 battle 会话")
    void shouldForwardLoadComplete() throws Exception {
        GCToSS.LoadComplete msg = GCToSS.LoadComplete.newBuilder().build();

        assertForwarded(msg.toByteArray(),
            GCToSS.MsgNum.eMsgToGSToSSFromGC_ReportLoadBattleComplete_VALUE,
            GCToSS.MsgNum.eMsgToGSToSSFromGC_ReportLoadBattleComplete_VALUE);
    }

    @Test
    @DisplayName("AskBuyGoods 应从 Gate 入口转发到 battle 会话")
    void shouldForwardAskBuyGoods() throws Exception {
        GCToSS.BuyGoods msg = GCToSS.BuyGoods.newBuilder()
            .setTypeid(5566)
            .build();

        assertForwarded(msg.toByteArray(),
            GCToSS.MsgNum.eMsgToGSToSSFromGC_AskBuyGoods_VALUE,
            GCToSS.MsgNum.eMsgToGSToSSFromGC_AskBuyGoods_VALUE);
    }

    @Test
    @DisplayName("AskUseGoods 应从 Gate 入口转发到 battle 会话")
    void shouldForwardAskUseGoods() throws Exception {
        GCToSS.UseGoods msg = GCToSS.UseGoods.newBuilder()
            .setGoodspos(3)
            .build();

        assertForwarded(msg.toByteArray(),
            GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseGoods_VALUE,
            GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseGoods_VALUE);
    }

    @Test
    @DisplayName("ReportAltarStrawSolder 应从 Gate 入口转发到 battle 会话")
    void shouldForwardReportAltarStrawSolder() throws Exception {
        GCToSS.ReportAltarStrawSolder msg = GCToSS.ReportAltarStrawSolder.newBuilder()
            .setIndex(305)
            .setType(22001)
            .build();

        assertForwarded(msg.toByteArray(),
            GCToSS.MsgNum.eMsgToGSToSSFromGC_ReportAltarStrawSolder_VALUE,
            GCToSS.MsgNum.eMsgToGSToSSFromGC_ReportAltarStrawSolder_VALUE);
    }

    @Test
    @DisplayName("AskAbsorbMonster 应从 Gate 入口转发到 battle 会话")
    void shouldForwardAskAbsorbMonster() throws Exception {
        GCToSS.Absorb msg = GCToSS.Absorb.newBuilder()
            .setRemoveid(1)
            .build();

        assertForwarded(msg.toByteArray(),
            GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAbsorbMonster_VALUE,
            GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAbsorbMonster_VALUE);
    }

    @Test
    @DisplayName("AskBuyRebornHero 应从 Gate 入口转发到 battle 会话")
    void shouldForwardAskBuyRebornHero() throws Exception {
        GCToSS.BuReborn msg = GCToSS.BuReborn.newBuilder().build();

        assertForwarded(msg.toByteArray(),
            GCToSS.MsgNum.eMsgToGSToSSFromGC_AskBuyRebornHero_VALUE,
            GCToSS.MsgNum.eMsgToGSToSSFromGC_AskBuyRebornHero_VALUE);
    }

    @Test
    @DisplayName("AskGasExplosion 应从 Gate 入口转发到 battle 会话")
    void shouldForwardAskGasExplosion() throws Exception {
        GCToSS.GasExplosion msg = GCToSS.GasExplosion.newBuilder().build();

        assertForwarded(msg.toByteArray(),
            GCToSS.MsgNum.eMsgToGSToSSFromGC_AskGasExplosion_VALUE,
            GCToSS.MsgNum.eMsgToGSToSSFromGC_AskGasExplosion_VALUE);
    }

    @Test
    @DisplayName("AskQuickBattleEnd 应从 Gate 入口转发到 battle 会话")
    void shouldForwardAskQuickBattleEnd() throws Exception {
        GCToSS.AskQuickBattleEnd msg = GCToSS.AskQuickBattleEnd.newBuilder()
            .setMsgid(GCToSS.MsgNum.eMsgToSSFromGS_AskQuickBattleEnd)
            .setOther(1)
            .build();

        assertForwarded(msg.toByteArray(),
            GCToSS.MsgNum.eMsgToSSFromGS_AskQuickBattleEnd_VALUE,
            GCToSS.MsgNum.eMsgToSSFromGS_AskQuickBattleEnd_VALUE);
    }

    private void assertForwarded(byte[] payload, int otherMsgId, int expectedBattleMsgId) throws Exception {

        handler.handle(wrapReportGcMsg(otherMsgId, payload), ctx);

        verify(enhancedBattleSessionManager).submitPlayerMessageByUser(
            eq(USER_GUID),
            eq(expectedBattleMsgId),
            argThat(bytes -> Arrays.equals(bytes, payload)),
            same(ctx));
    }

    private GSToSS.ReportGCMsg wrapReportGcMsg(int otherMsgId, byte[] payload) {
        return GSToSS.ReportGCMsg.newBuilder()
            .setNsid(NSID)
            .setOthermsgid(otherMsgId)
            .setOthermsg(new String(payload, StandardCharsets.ISO_8859_1))
            .build();
    }
}
