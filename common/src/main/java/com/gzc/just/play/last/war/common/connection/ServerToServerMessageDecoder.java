package com.gzc.just.play.last.war.common.connection;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;

import java.nio.ByteOrder;

/**
 * 服务器与服务器之间通信用的消息解码器
 * 使用小端序解码，与Unity客户端协议兼容
 */
public class ServerToServerMessageDecoder extends LengthFieldBasedFrameDecoder {
    
    /** 服务器间单帧上限：CS 下发的配置表中，SkillModelBuf 302 条 × 4976B ≈ 1.5MB，
     *  C++ 原件对该下发不分包，故上限必须高于最大配置表，否则整帧被丢弃并断开连接。 */
    private static final int MAX_FRAME_LENGTH = 16 * 1024 * 1024;

    public ServerToServerMessageDecoder() {
        // 使用小端序配置，长度字段偏移0，长度字段长度4字节。
        // 长度字段“含自身 4 字节”（与 C++ SNetHeader.size 及 acceptor 的 addNettyCodec 一致），
        // 因此 lengthAdjustment = -4：实际内容长度 = 读到的长度值 - 4。
        super(ByteOrder.LITTLE_ENDIAN, MAX_FRAME_LENGTH, 0, 4, -4, 4, true);
    }
    
    @Override
    protected Object decode(ChannelHandlerContext ctx, ByteBuf in) throws Exception {
        ByteBuf frame = (ByteBuf) super.decode(ctx, in);
        if (frame == null) {
            return null;
        }
        
        try {
            // 读取消息ID
            if (frame.readableBytes() < 4) {
                throw new IllegalArgumentException("Frame too short to contain message ID");
            }
            int messageId = frame.readIntLE();
            
            // 读取消息体
            byte[] data = new byte[frame.readableBytes()];
            frame.readBytes(data);
            
            return new ServerMessage(messageId, data);
        } finally {
            frame.release();
        }
    }
    
    /**
     * 服务器消息
     */
    public static class ServerMessage {
        private final int messageId;
        private final byte[] data;
        
        public ServerMessage(int messageId, byte[] data) {
            this.messageId = messageId;
            this.data = data;
        }
        
        public int getMessageId() {
            return messageId;
        }
        
        public byte[] getData() {
            return data;
        }
    }
}