package com.gzc.just.play.last.war.centralserver.heartbeat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicLong;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.centralserver.connection.SceneServerIdentity;
import com.gzc.just.play.last.war.centralserver.connection.SceneServerRegistry;
import com.gzc.just.play.last.war.centralserver.handler.GsToCsHeartbeatHandler;
import com.gzc.just.play.last.war.centralserver.handler.SsToCsHeartbeatHandler;
import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.FrameworkServerType;
import com.gzc.just.play.last.war.common.handler.MessageHandlerManager;
import com.gzc.just.play.last.war.protobuf.cs.cstogs.CSToGS;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.protobuf.gs.gstocs.GSToCS;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;

/**
 * 中心服心跳入站处理器回归测试：GS→CS 与 SS→CS 同为 8193，靠 (peer, msgId) 分表共存。
 *
 * 由 {@code common/heartbeat/ServerHeartbeatHandlersTest} 拆分而来，随 handler 归服迁入本模块。
 */
@DisplayName("中心服心跳：按方向注册与同值共存")
class CentralHeartbeatHandlersTest {

    private static MessageHandler annotationOf(Class<?> type) {
        MessageHandler ann = type.getAnnotation(MessageHandler.class);
        assertNotNull(ann, type.getSimpleName() + " SHALL 标注 @MessageHandler");
        return ann;
    }

    @Test
    @DisplayName("GS→CS 心跳 SHALL 注册在 CENTRAL_SERVER / peer=GS / 8193")
    void gsToCsHandlerRegistration() {
        MessageHandler ann = annotationOf(GsToCsHeartbeatHandler.class);
        assertEquals(MessagePeer.GS, ann.peer());
        assertEquals(1, ann.serverTypes().length);
        assertEquals(ServerType.CENTRAL_SERVER, ann.serverTypes()[0]);
        assertEquals(GSToCS.MsgID.eMsgToCSFromGS_AskPing_VALUE, new GsToCsHeartbeatHandler().getMessageId());
    }

    @Test
    @DisplayName("SS→CS 心跳 SHALL 注册在 CENTRAL_SERVER / peer=SS / 8193（与 GS→CS 同值不同义）")
    void ssToCsHandlerRegistration() {
        MessageHandler ann = annotationOf(SsToCsHeartbeatHandler.class);
        assertEquals(MessagePeer.SS, ann.peer());
        assertEquals(1, ann.serverTypes().length);
        assertEquals(ServerType.CENTRAL_SERVER, ann.serverTypes()[0]);
        assertEquals(SSToCS.MsgID.eMsgToCSFromSS_AskPing_VALUE, new SsToCsHeartbeatHandler().getMessageId());
    }

    @Test
    @DisplayName("CentralServer 下 (GS,8193) 与 (SS,8193) SHALL 共存且互不覆盖")
    void sameMsgIdDifferentPeerCoexist() {
        MessageHandlerManager manager = new MessageHandlerManager(
            FrameworkServerType.CENTRAL_SERVER);
        manager.registerHandler(new GsToCsHeartbeatHandler());
        manager.registerHandler(new SsToCsHeartbeatHandler());

        assertEquals("GsToCsHeartbeatHandler",
            manager.getHandler(GSToCS.MsgID.eMsgToCSFromGS_AskPing_VALUE, MessagePeer.GS).getName());
        assertEquals("SsToCsHeartbeatHandler",
            manager.getHandler(SSToCS.MsgID.eMsgToCSFromSS_AskPing_VALUE, MessagePeer.SS).getName());
        assertNotSame(
            manager.getHandler(8193, MessagePeer.GS),
            manager.getHandler(8193, MessagePeer.SS));
    }

    @Test
    @DisplayName("Scenario 1.1：SS→CS 心跳 SHALL 刷新该 SS 实例的 ping 新鲜时间")
    void scenario1_1_ssPingRefreshesFreshness() throws Exception {
        AtomicLong now = new AtomicLong(1_000_000L);
        SceneServerRegistry registry = new SceneServerRegistry(now::get);
        EmbeddedChannel channel = new EmbeddedChannel();
        SceneServerIdentity.writeSsid(channel, 7);
        registry.register(7, channel);
        now.addAndGet(120_000L);
        assertNull(registry.selectLeastLoadedSsid(), "前置条件：实例已超过 60 秒阈值");

        SsToCsHeartbeatHandler handler = new SsToCsHeartbeatHandler();
        Field field = SsToCsHeartbeatHandler.class.getDeclaredField("sceneServerRegistry");
        field.setAccessible(true);
        field.set(handler, registry);
        handler.configureCommandSink((route, command) -> command.run());

        ChannelHandlerContext ctx = mock(ChannelHandlerContext.class);
        when(ctx.channel()).thenReturn(channel);

        handler.handle(SSToCS.AskPing.getDefaultInstance(), ctx);

        assertEquals(Integer.valueOf(7), registry.selectLeastLoadedSsid(),
            "收到 SS ping 后该实例 SHALL 重新变为新鲜");
    }

    @Test
    @DisplayName("Scenario 1.2：同值 GS→CS 心跳 SHALL NOT 刷新任何 SS 实例的新鲜时间")
    void scenario1_2_gsPingDoesNotRefreshFreshness() throws Exception {
        AtomicLong now = new AtomicLong(1_000_000L);
        SceneServerRegistry registry = new SceneServerRegistry(now::get);
        EmbeddedChannel channel = new EmbeddedChannel();
        SceneServerIdentity.writeSsid(channel, 7);
        registry.register(7, channel);
        now.addAndGet(120_000L);
        assertNull(registry.selectLeastLoadedSsid(), "前置条件：实例已超过 60 秒阈值");

        GsToCsHeartbeatHandler handler = new GsToCsHeartbeatHandler();
        ChannelHandlerContext ctx = mock(ChannelHandlerContext.class);
        when(ctx.channel()).thenReturn(channel);

        handler.handle(GSToCS.Asking.getDefaultInstance(), ctx);

        assertNull(registry.selectLeastLoadedSsid(),
            "GS 发来的 8193 SHALL NOT 刷新任何 SS 实例的新鲜时间");
        assertThrows(NoSuchFieldException.class,
            () -> GsToCsHeartbeatHandler.class.getDeclaredField("sceneServerRegistry"),
            "GS→CS handler SHALL NOT 持有 SS 注册表");
    }

    @Test
    @DisplayName("Scenario 3.1：GS→CS 回包 time SHALL 回显请求 time")
    void scenario3_1_gsToCsPongEchoesRequestTime() throws Exception {
        long requestTime = 123456789L;
        EmbeddedChannel channel = new EmbeddedChannel();
        ChannelHandlerContext ctx = mock(ChannelHandlerContext.class);
        when(ctx.channel()).thenReturn(channel);

        new GsToCsHeartbeatHandler().handle(
            GSToCS.Asking.newBuilder().setTime(requestTime).build(), ctx);

        CSToGS.AskPing pong = CSToGS.AskPing.parseFrom(
            readPongPayload(channel, CSToGS.MsgID.eMsgToGSFromCS_AskPingRet_VALUE));
        assertEquals(CSToGS.MsgID.eMsgToGSFromCS_AskPingRet, pong.getMgsid());
        assertEquals(requestTime, pong.getTime(), "回包 time SHALL 回显请求 time，而非应答时刻");
    }

    @Test
    @DisplayName("Scenario 3.1：SS→CS 回包 time SHALL 回显请求 time")
    void scenario3_1_ssToCsPongEchoesRequestTime() throws Exception {
        long requestTime = 987654321L;
        EmbeddedChannel channel = new EmbeddedChannel();
        ChannelHandlerContext ctx = mock(ChannelHandlerContext.class);
        when(ctx.channel()).thenReturn(channel);

        new SsToCsHeartbeatHandler().handle(
            SSToCS.AskPing.newBuilder().setTime(requestTime).build(), ctx);

        CSToSS.PingRet pong = CSToSS.PingRet.parseFrom(
            readPongPayload(channel, CSToSS.MsgId.eMsgToSSFromCS_AskPingRet_VALUE));
        assertEquals(CSToSS.MsgId.eMsgToSSFromCS_AskPingRet, pong.getMsgid());
        assertEquals(requestTime, pong.getTime(), "回包 time SHALL 回显请求 time，而非应答时刻");
    }

    private static byte[] readPongPayload(EmbeddedChannel channel, int expectedMsgId) {
        ByteBuf out = channel.readOutbound();
        assertNotNull(out, "SHALL 写出心跳回包");
        try {
            assertEquals(expectedMsgId, out.getIntLE(0));
            byte[] payload = new byte[out.readableBytes() - 4];
            out.getBytes(4, payload);
            return payload;
        } finally {
            out.release();
        }
    }
}
