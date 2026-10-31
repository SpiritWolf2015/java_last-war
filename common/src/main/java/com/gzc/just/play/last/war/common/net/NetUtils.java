package com.gzc.just.play.last.war.common.net;

import java.nio.ByteOrder;

import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPipeline;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;
import io.netty.handler.codec.LengthFieldPrepender;
import io.netty.util.AttributeKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.connection.ServerToServerMessageDecoder;
import com.gzc.just.play.last.war.common.serializer.MessageSerializer;
import com.gzc.just.play.last.war.common.serializer.SerializerFactory;

/**
 * 网络工具类，提供统一的消息发送接口
 * 支持不同的序列化方式（Java序列化、Protobuf等）
 */
public class NetUtils {
    private static final Logger LOGGER = LoggerFactory.getLogger(NetUtils.class);

    private NetUtils() {
    }

    /**
     * 使用当前配置的序列化方式发送消息
     */
    public static void sendMsg(Channel channel, int msgId, Object netMsg) {
        MessageSerializer serializer = SerializerFactory.getSerializer();
        sendMessage(channel, msgId, netMsg, serializer);
    }

    /**
     * 使用指定的序列化器发送消息
     */
    private static void sendMessage(Channel channel, int msgId, Object netMsg, MessageSerializer serializer) {
        byte[] msgData = serializer.serializeToBytes(netMsg);
        if (null == msgData) {
            LOGGER.error("serializeToBytes return null,msgId={}", msgId);
            throw new RuntimeException("serializeToBytes return null,msgId=" + msgId);
        }

        // 创建Unity客户端兼容的消息格式：[4字节消息ID][消息体]
        // LengthFieldPrepender会自动在前面添加长度字段
        io.netty.buffer.ByteBuf buffer = io.netty.buffer.Unpooled.buffer();
        buffer.order(ByteOrder.LITTLE_ENDIAN);
        // 写入消息ID
        buffer.writeIntLE(msgId);
        // 写入消息体
        buffer.writeBytes(msgData);

        LOGGER.debug("send msg id={},dataLen={}", msgId, msgData.length);
        // 发送消息
        channel.writeAndFlush(buffer);
    }

    // 添加消息编码和解码器，支持与 Unity 客户端及服务器间通信的兼容性
    public static void addNettyCodec(ChannelPipeline pipeline) {
        // 解码器：长度字段“含自身 4 字节”（C++ SNetHeader.size 的语义），
        // lengthAdjustment = -4 表示实际内容长度 = 读到的长度值 - 4（去掉长度字段本身）。
        pipeline.addLast("decoder", new LengthFieldBasedFrameDecoder(
            ByteOrder.LITTLE_ENDIAN, 1024 * 1024, 0, 4, -4, 4, true));
        // 编码器：LengthFieldPrepender 长度“含自身 4 字节”，与 C++ 客户端 / 服务器间约定一致。
        pipeline.addLast("encoder", new LengthFieldPrepender(
            ByteOrder.LITTLE_ENDIAN, 4, 0, true));
    }

    // 发送转发消息给客户端
    public static void sendForwardMsg(ChannelHandlerContext clientCtx, int msgId, byte[] payload) {
        // 直接把 需要转发Msg 的二进制体按 [MsgId][Body] 小端格式写入客户端连接，这样中央服/场景服的实际数据消息会原样送达客户端，不再经过二次序列化
        ByteBuf buffer = clientCtx.alloc().buffer(4 + payload.length);
        buffer.order(ByteOrder.LITTLE_ENDIAN);
        buffer.writeIntLE(msgId);
        buffer.writeBytes(payload);
        LOGGER.debug("sendForwardMsg msg id={},dataLen={}", msgId, payload.length);
        clientCtx.writeAndFlush(buffer);
    }

    /**
     * 直接发送二进制消息（已序列化的payload），自动添加消息ID头
     * 适用于转发消息或已手动序列化的场景，支持Channel参数
     */
    public static void sendByteMsg(Channel channel, int msgId, byte[] payload) {
        if (channel == null || !channel.isActive()) {
            return;
        }
        ByteBuf buffer = channel.alloc().buffer(4 + payload.length);
        buffer.order(ByteOrder.LITTLE_ENDIAN);
        buffer.writeIntLE(msgId);
        buffer.writeBytes(payload);
        LOGGER.debug("sendByteMsg msg id={},dataLen={}", msgId, payload.length);
        channel.writeAndFlush(buffer);
    }

    public static void sendServerMessage(Channel channel, int msgId, Object msg) throws java.io.IOException {
        MessageSerializer serializer = SerializerFactory.getSerializer();
        byte[] payload = serializer.serializeToBytes(msg);
        if (payload == null) {
            throw new java.io.IOException("serializeToBytes returned null,msgId=" + msgId);
        }
        ServerToServerMessageDecoder.ServerMessage serverMessage =
            new ServerToServerMessageDecoder.ServerMessage(msgId, payload);
        channel.writeAndFlush(serverMessage);
    }

    /**
     * 从 Channel 属性中解析 game client Net ID
     */
    public static Integer resolveGcNetId(ChannelHandlerContext ctx) {
        AttributeKey<Integer> gcnidKey = AttributeKey.valueOf("gcnid");
        Integer gcnid = ctx.channel().attr(gcnidKey).get();
        if (gcnid != null) {
            return gcnid;
        }

        AttributeKey<Integer> nsidKey = AttributeKey.valueOf("nsid");
        gcnid = ctx.channel().attr(nsidKey).get();
        if (gcnid != null) {
            return gcnid;
        }

        AttributeKey<Long> sessionKey = AttributeKey.valueOf("sessionId");
        Long sessionId = ctx.channel().attr(sessionKey).get();
        if (sessionId != null) {
            return sessionId.intValue();
        }
        return null;
    }

}
