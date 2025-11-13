package com.gzc.just.play.last.war.common.net;

import com.gzc.just.play.last.war.common.message.Message;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToByteEncoder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteOrder;

public class MessageEncoder extends MessageToByteEncoder<Message> {
    private static final Logger logger = LoggerFactory.getLogger(MessageEncoder.class);

    private static final ByteOrder BYTE_ORDER = ByteOrder.LITTLE_ENDIAN;

    @Override
    protected void encode(ChannelHandlerContext ctx, Message message, ByteBuf out) throws Exception {

        if (message.getBody() != null) {
            message.getHeader().setLength(message.getBody().length);
        } else {
            message.getHeader().setLength(0);
        }

        out.order(BYTE_ORDER).writeInt(message.getHeader().getMessageId());
        out.order(BYTE_ORDER).writeInt(message.getHeader().getLength());
        out.order(BYTE_ORDER).writeInt(message.getHeader().getSessionId());
        out.order(BYTE_ORDER).writeInt(message.getHeader().getSequence());
        out.order(BYTE_ORDER).writeLong(message.getHeader().getTimestamp());
        out.order(BYTE_ORDER).writeInt(message.getHeader().getExt());

        if (message.getBody() != null && message.getBody().length > 0) {
            out.order(BYTE_ORDER).writeBytes(message.getBody());
        }

        if (logger.isDebugEnabled()) {
            logger.debug("Encoded message: messageId={}, length={}, sessionId={}", 
                       message.getHeader().getMessageId(), 
                       message.getHeader().getLength(),
                       message.getHeader().getSessionId());
        }
    }
}
