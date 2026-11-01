package com.gzc.just.play.last.war.common.net;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.connection.ServerToServerMessageDecoder;
import com.gzc.just.play.last.war.common.connection.ServerToServerMessageEncoder;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;

/**
 * NetUtils 两种发送入口与 channel pipeline 的匹配关系。
 *
 * <p>历史缺陷：central-server 在 acceptor 侧连接上调用 sendServerMessage()，写出的
 * ServerMessage 对象没有对应的出站编码器，Netty 静默丢弃，导致建战请求 16500 从未到达
 * SceneServer（日志却打印发送成功）。本测试把该约束固化下来。</p>
 *
 * <p>注意：LengthFieldPrepender 会向出站队列写入「长度字段」与「消息体」两个 ByteBuf，
 * 对端按字节流拼接解析，因此断言前 SHALL 先把出站队列里的 ByteBuf 合并成一帧。</p>
 */
@DisplayName("NetUtils：发送入口与 pipeline 匹配")
class NetUtilsSendApiTest {

    private static final int MSG_ID = CSToSS.MsgId.eMsgToSSFromCS_CreateBattle_VALUE;

    @Test
    @DisplayName("acceptor 侧连接用 sendMsg 发出的帧 SHALL 被服务器间解码器解出")
    void sendMsgFrameIsDecodableByServerDecoder() {
        CSToSS.CreateBattle createBattle = CSToSS.CreateBattle.newBuilder()
            .setBattleid(1L)
            .setMapid(1001)
            .build();
        EmbeddedChannel acceptor = new EmbeddedChannel();
        NetUtils.addNettyCodec(acceptor.pipeline());

        NetUtils.sendMsg(acceptor, MSG_ID, createBattle);

        ByteBuf frame = drainOutbound(acceptor);
        assertFalse(frame.readableBytes() == 0, "acceptor 侧 SHALL 产出一帧出站数据");
        EmbeddedChannel peer = new EmbeddedChannel(new ServerToServerMessageDecoder());
        peer.writeInbound(frame);
        ServerToServerMessageDecoder.ServerMessage decoded = peer.readInbound();
        assertNotNull(decoded, "对端 SHALL 解码出服务器间消息");
        assertEquals(MSG_ID, decoded.getMessageId());
        assertArrayEquals(createBattle.toByteArray(), decoded.getData());
    }

    @Test
    @DisplayName("acceptor 侧连接用 sendServerMessage SHALL 写失败，不得静默成功")
    void sendServerMessageIsRejectedByAcceptorPipeline() {
        EmbeddedChannel acceptor = new EmbeddedChannel();
        NetUtils.addNettyCodec(acceptor.pipeline());
        ServerToServerMessageDecoder.ServerMessage serverMessage =
            new ServerToServerMessageDecoder.ServerMessage(MSG_ID, new byte[] {1, 2, 3});

        acceptor.writeAndFlush(serverMessage);
        acceptor.flushOutbound();

        // EmbeddedChannel 的 promise 对未编码对象同样标记成功（真实 NIO channel 会失败），
        // 因此判定的落点是「有没有被编码成字节帧」：没有编码器就 SHALL 拿不到 ByteBuf。
        Object written = acceptor.readOutbound();
        assertFalse(written instanceof ByteBuf,
            "只装了 addNettyCodec 的 pipeline SHALL 无法把 ServerMessage 编码成字节帧");
    }

    @Test
    @DisplayName("两种发送入口产出的字节 SHALL 逐字节相同（切换入口不改线格式）")
    void bothSendApisProduceIdenticalBytes() throws Exception {
        CSToSS.CreateBattle createBattle = CSToSS.CreateBattle.newBuilder()
            .setBattleid(1L)
            .setMapid(1001)
            .build();

        EmbeddedChannel acceptor = new EmbeddedChannel();
        NetUtils.addNettyCodec(acceptor.pipeline());
        NetUtils.sendMsg(acceptor, MSG_ID, createBattle);
        ByteBuf bySendMsg = drainOutbound(acceptor);

        EmbeddedChannel serverLink = new EmbeddedChannel(new ServerToServerMessageEncoder());
        NetUtils.sendServerMessage(serverLink, MSG_ID, createBattle);
        ByteBuf bySendServerMessage = drainOutbound(serverLink);

        assertArrayEquals(toArray(bySendServerMessage), toArray(bySendMsg),
            "两种入口 SHALL 产出逐字节相同的帧");
    }

    /**
     * 把出站队列里的所有 ByteBuf 合并成一帧（LengthFieldPrepender 会拆成两段）。
     *
     * @param channel 已写入出站数据的通道
     * @return 合并后的帧；队列为空时返回空缓冲区
     */
    private static ByteBuf drainOutbound(EmbeddedChannel channel) {
        ByteBuf merged = Unpooled.buffer();
        Object pending = channel.readOutbound();
        while (pending != null) {
            ByteBuf part = (ByteBuf) pending;
            merged.writeBytes(part);
            part.release();
            pending = channel.readOutbound();
        }
        return merged;
    }

    /**
     * 把 ByteBuf 转成字节数组，便于逐字节比较。
     *
     * @param buffer 待转换的缓冲区
     * @return 缓冲区当前可读字节的副本
     */
    private static byte[] toArray(ByteBuf buffer) {
        byte[] bytes = new byte[buffer.readableBytes()];
        buffer.readBytes(bytes);
        return bytes;
    }
}
