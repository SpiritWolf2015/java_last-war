package com.gzc.just.play.last.war.sceneserver.heartbeat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.protobuf.gs.gstoss.GSToSS;
import com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS;
import com.gzc.just.play.last.war.sceneserver.handler.GsToSsHeartbeatHandler;

/**
 * 场景服心跳入站处理器回归测试：GS→SS 用 16385，不是 8193。
 *
 * 由 {@code common/heartbeat/ServerHeartbeatHandlersTest} 拆分而来，随 handler 归服迁入本模块。
 */
@DisplayName("场景服心跳：GS→SS 按方向注册")
class SceneHeartbeatHandlersTest {

    @Test
    @DisplayName("GS→SS 心跳 SHALL 注册在 SCENE_SERVER / peer=GS / 16385（不是 8193）")
    void gsToSsHandlerRegistration() {
        MessageHandler ann = GsToSsHeartbeatHandler.class.getAnnotation(MessageHandler.class);
        assertNotNull(ann, "GsToSsHeartbeatHandler SHALL 标注 @MessageHandler");
        assertEquals(MessagePeer.GS, ann.peer());
        assertEquals(1, ann.serverTypes().length);
        assertEquals(ServerType.SCENE_SERVER, ann.serverTypes()[0]);
        assertEquals(GSToSS.MsgID.eMsgToSSFromGS_AskPing_VALUE, new GsToSsHeartbeatHandler().getMessageId());
    }

    @Test
    @DisplayName("Scenario 3.1：GS→SS 回包 time SHALL 回显请求 time")
    void scenario3_1_gsToSsPongEchoesRequestTime() throws Exception {
        long requestTime = 555555555L;
        EmbeddedChannel channel = new EmbeddedChannel();
        ChannelHandlerContext ctx = mock(ChannelHandlerContext.class);
        when(ctx.channel()).thenReturn(channel);

        new GsToSsHeartbeatHandler().handle(
            GSToSS.AskPing.newBuilder().setTime(requestTime).build(), ctx);

        ByteBuf out = channel.readOutbound();
        assertNotNull(out, "SHALL 写出心跳回包");
        try {
            assertEquals(SSToGS.MsgID.eMsgToGSFromSS_AskPingRet_VALUE, out.getIntLE(0));
            byte[] payload = new byte[out.readableBytes() - 4];
            out.getBytes(4, payload);
            SSToGS.AskPingRet pong = SSToGS.AskPingRet.parseFrom(payload);
            assertEquals(SSToGS.MsgID.eMsgToGSFromSS_AskPingRet, pong.getMgsid());
            assertEquals(requestTime, pong.getTime(), "回包 time SHALL 回显请求 time，而非应答时刻");
        } finally {
            out.release();
        }
    }
}
