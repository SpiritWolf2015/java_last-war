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
     * 使用当前配置的序列化方式发送消息（写出 ByteBuf，帧体为 [int32LE msgId][payload]）。
     *
     * <p>适用于 pipeline 只装了 {@link #addNettyCodec(ChannelPipeline)} 的连接，也就是
     * acceptor 侧连接（服务器接受进来的连接）与客户端连接。若目标是装了
     * {@code ServerToServerMessageEncoder} 的连接，请改用
     * {@link #sendServerMessage(Channel, int, Object)}。</p>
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
        logWriteFailure(channel.writeAndFlush(buffer), msgId, channel);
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

    /**
     * 发送服务器间消息（写出 {@code ServerMessage} 对象，由 {@code ServerToServerMessageEncoder} 编码）。
     *
     * <p>只适用于装了 {@code ServerToServerMessageEncoder} 的连接，即
     * {@code ServerConnectionManager} 主动连出的连接。acceptor 侧连接（服务器接受进来的连接）
     * 的 pipeline 只有 {@link #addNettyCodec(ChannelPipeline)}，无法编码该对象，
     * 误用会导致消息被静默丢弃，那种场景 SHALL 改用 {@link #sendMsg(Channel, int, Object)}。</p>
     */
    public static void sendServerMessage(Channel channel, int msgId, Object msg) throws java.io.IOException {
        MessageSerializer serializer = SerializerFactory.getSerializer();
        byte[] payload = serializer.serializeToBytes(msg);
        if (payload == null) {
            throw new java.io.IOException("serializeToBytes returned null,msgId=" + msgId);
        }
        ServerToServerMessageDecoder.ServerMessage serverMessage =
            new ServerToServerMessageDecoder.ServerMessage(msgId, payload);
        logWriteFailure(channel.writeAndFlush(serverMessage), msgId, channel);
    }

    /**
     * 记录发送失败：Netty 的写失败只体现在 {@code ChannelFuture} 上，不抛异常，
     * 不登记就会出现「调用方判定成功、对端从未收到」的静默丢包。
     *
     * @param future 写操作返回的 future，可为 null
     * @param msgId  消息 ID，用于定位是哪条消息丢了
     * @param channel 目标连接，用于记录对端地址与连接活性
     */
    private static void logWriteFailure(io.netty.channel.ChannelFuture future, int msgId, Channel channel) {
        if (future == null) {
            return;
        }
        future.addListener(listener -> {
            if (!listener.isSuccess()) {
                LOGGER.warn("Failed to send msgId={} to {}, channelActive={}, cause={}",
                    msgId, channel != null ? channel.remoteAddress() : "unknown",
                    channel != null && channel.isActive(), listener.cause() != null
                        ? listener.cause().toString() : "unknown");
            }
        });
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
