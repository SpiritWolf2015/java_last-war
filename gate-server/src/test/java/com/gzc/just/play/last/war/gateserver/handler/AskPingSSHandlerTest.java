package com.gzc.just.play.last.war.gateserver.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.concurrent.atomic.AtomicReference;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.UnpooledByteBufAllocator;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;

/**
 * 锁定 gate-server 侧 AskPingSS(16385) 的本地应答行为。
 *
 * 核心回归点：回包**不得**依赖 guid / nsid / 战斗会话绑定。Unity 客户端
 * NetworkManager.cs:228-236 连续 200 帧无下行即断线，若大厅阶段不回包，修复等于无效。
 */
class AskPingSSHandlerTest {

    private static final long PING_TIME = 123456789L;

    @Test
    void repliesPingRetEvenWithoutBattleSessionBinding() throws Exception {
        AskPingSSHandler handler = new AskPingSSHandler();
        assertEquals(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskPingSS_VALUE, handler.getMessageId());

        ChannelHandlerContext ctx = newCapturingContext();
        AtomicReference<Object> written = WRITTEN;

        handler.handle(buildPing(), ctx);

        Object out = written.get();
        assertNotNull(out, "必须写出 PingRet：客户端连续 200 帧无下行会判定超时并断开");
        assertPingRetFrame((ByteBuf) out);
    }

    @Test
    void acceptsSerializedByteArrayPayload() throws Exception {
        AskPingSSHandler handler = new AskPingSSHandler();

        ChannelHandlerContext ctx = newCapturingContext();
        AtomicReference<Object> written = WRITTEN;

        handler.handle(buildPing().toByteArray(), ctx);

        Object out = written.get();
        assertNotNull(out, "byte[] 形态的入参同样必须回包");
        assertPingRetFrame((ByteBuf) out);
    }

    private static GCToSS.AskPingSS buildPing() {
        return GCToSS.AskPingSS.newBuilder()
                .setMsgnum(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskPingSS)
                .setTime(PING_TIME)
                .build();
    }

    private static final AtomicReference<Object> WRITTEN = new AtomicReference<>();

    private static ChannelHandlerContext newCapturingContext() {
        WRITTEN.set(null);
        ChannelHandlerContext ctx = mock(ChannelHandlerContext.class);
        Channel channel = mock(Channel.class);
        when(ctx.channel()).thenReturn(channel);
        when(channel.isActive()).thenReturn(true);
        when(ctx.alloc()).thenReturn(new UnpooledByteBufAllocator(false));
        when(ctx.writeAndFlush(any())).thenAnswer(invocation -> {
            WRITTEN.set(invocation.getArgument(0));
            return null;
        });
        return ctx;
    }

    private static void assertPingRetFrame(ByteBuf buf) throws Exception {
        try {
            // 帧头 msgId 必须是 1。GSToGC.MsgID 的首个枚举值是 eMsgToGCFromGS_Begin = 0，
            // proto2 optional enum 默认值取首个值，不显式 setMsgid 会让客户端收到 msgId=0。
            assertEquals(1, buf.getIntLE(0), "PingRet 帧头 msgId 必须是 1，而不是默认的 0");

            byte[] payload = new byte[buf.readableBytes() - 4];
            buf.getBytes(4, payload);

            GSToGC.PingRet ret = GSToGC.PingRet.parseFrom(payload);
            assertEquals(GSToGC.MsgID.eMsgToGCFromGS_GCAskPingRet, ret.getMsgid());
            assertEquals(PING_TIME, ret.getTime(), "time 必须回显请求中的 time");
            assertEquals(1, ret.getFlag());
        } finally {
            buf.release();
        }
    }
}
