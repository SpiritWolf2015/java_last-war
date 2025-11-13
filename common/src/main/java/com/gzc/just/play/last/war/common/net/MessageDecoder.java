package com.gzc.just.play.last.war.common.net;

import com.gzc.just.play.last.war.common.message.Message;
import com.gzc.just.play.last.war.common.message.MessageHeader;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.ByteToMessageDecoder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteOrder;
import java.util.List;

public class MessageDecoder extends ByteToMessageDecoder {
    private static final Logger logger = LoggerFactory.getLogger(MessageDecoder.class);

    private static final int HEADER_LENGTH = 28;

    private static final ByteOrder BYTE_ORDER = ByteOrder.LITTLE_ENDIAN;

    @Override
    protected void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) throws Exception {

        if (in.readableBytes() < HEADER_LENGTH) {
            return;
        }

        in.markReaderIndex();

        int messageId = in.order(BYTE_ORDER).readInt();
        int length = in.order(BYTE_ORDER).readInt();
        int sessionId = in.order(BYTE_ORDER).readInt();
        int sequence = in.order(BYTE_ORDER).readInt();
        long timestamp = in.order(BYTE_ORDER).readLong();
        int ext = in.order(BYTE_ORDER).readInt();

        if (length < 0 || length > 1024 * 1024) { 
            logger.warn("Invalid message length: {}, messageId: {}, sessionId: {}", 
                       length, messageId, sessionId);
            in.resetReaderIndex();
            return;
        }

        if (in.readableBytes() < length) {
            in.resetReaderIndex();
            return;
        }

        byte[] body = new byte[length];
        in.order(BYTE_ORDER).readBytes(body);

        MessageHeader header = new MessageHeader();
        header.setMessageId(messageId);
        header.setLength(length);
        header.setSessionId(sessionId);
        header.setSequence(sequence);
        header.setTimestamp(timestamp);
        header.setExt(ext);

        Message message = new Message();
        message.setHeader(header);
        message.setBody(body);

        out.add(message);

        if (logger.isDebugEnabled()) {
            logger.debug("Decoded message: messageId={}, length={}, sessionId={}", 
                       messageId, length, sessionId);
        }
    }
}
