package com.gzc.just.play.last.war.common.connection;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToByteEncoder;

/**
 * 服务器与服务器之间通信用的消息编码器
 */
public class ServerToServerMessageEncoder extends MessageToByteEncoder<ServerToServerMessageDecoder.ServerMessage> {

    @Override
    protected void encode(ChannelHandlerContext ctx, ServerToServerMessageDecoder.ServerMessage msg, ByteBuf out)
        throws Exception {
        byte[] payload = msg.getData();
        // 长度字段“含自身 4 字节”，与 acceptor 的 addNettyCodec（LengthFieldPrepender lengthIncludesLengthField=true）
        // 以及服务器间解码器（lengthAdjustment=-4）完全一致。
        int messageLength = Integer.BYTES + Integer.BYTES + (payload != null ? payload.length : 0);
        out.writeIntLE(messageLength);
        out.writeIntLE(msg.getMessageId());
        if (payload != null && payload.length > 0) {
            out.writeBytes(payload);
        }
    }
}
