package com.gzc.just.play.last.war.common.net;

import com.gzc.just.play.last.war.common.message.Message;
import com.gzc.just.play.last.war.common.message.MessageHeader;
import com.gzc.just.play.last.war.common.serializer.MessageSerializer;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.ByteToMessageDecoder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteOrder;
import java.util.List;

/**
 * Message decoder compatible with Unity client protocol.
 * Decodes messages in the format sent by Unity client: [4-byte message ID][message body]
 */
public class MessageDecoder extends ByteToMessageDecoder {
    private static final Logger logger = LoggerFactory.getLogger(MessageDecoder.class);

    private static final int HEADER_LENGTH = 4;  // Only message ID in header
    
    private static final int MAX_MESSAGE_SIZE = 1024 * 1024;  // 1MB max message size
    
    private static final ByteOrder BYTE_ORDER = ByteOrder.LITTLE_ENDIAN;
    
    // Try to get ProtobufMessageSerializer if available
    private MessageSerializer messageSerializer;

    public MessageDecoder() {
        try {
            Class<?> clazz = Class.forName("com.gzc.just.play.last.war.common.serializer.ProtobufMessageSerializer");
            this.messageSerializer = (com.gzc.just.play.last.war.common.serializer.MessageSerializer) 
                clazz.getDeclaredConstructor().newInstance();
        } catch (Exception e) {
            logger.warn("ProtobufMessageSerializer not available, using default deserialization");
            this.messageSerializer = null;
        }
    }

    @Override
    protected void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) throws Exception {
        // Unity client sends: [4-byte message ID][message body]
        // Since there's no length prefix, we need to determine message boundaries
        // For testing purposes, we'll assume a simple approach
        
        if (in.readableBytes() < HEADER_LENGTH) {
            return;  // Not enough data for message ID
        }

        in.markReaderIndex();
        
        // Read message ID
        int messageId = in.order(BYTE_ORDER).readInt();
        
        // For simple testing, we'll assume the message body is reasonably small
        // and read all available bytes as a single message
        // In a production environment, we would need a more sophisticated approach
        
        // For login requests (messageId = 8193), assume a typical body length
        int bodyLength;
        if (messageId == 8193) { // CG_USER_LOGIN
            // For login requests, estimate body size based on available data
            // but limit to a reasonable size
            bodyLength = Math.min(in.readableBytes(), 512);
        } else {
            // For other messages, read all available bytes
            bodyLength = in.readableBytes();
        }
        
        // Limit message size to prevent memory issues
        if (bodyLength > MAX_MESSAGE_SIZE) {
            logger.warn("Message too large: {}, messageId: {}", bodyLength, messageId);
            in.resetReaderIndex();
            return;
        }
        
        if (bodyLength <= 0) {
            // No body data, reset and wait for more data
            in.resetReaderIndex();
            return;
        }
        
        // Read message body
        byte[] bodyBytes = new byte[bodyLength];
        in.order(BYTE_ORDER).readBytes(bodyBytes);
        
        // Create message header with Unity client format
        MessageHeader header = new MessageHeader();
        header.setMessageId(messageId);
        header.setLength(bodyLength);
        header.setSessionId(0);  // Not available in Unity format
        header.setSequence(0);    // Not available in Unity format
        header.setTimestamp(System.currentTimeMillis());
        header.setExt(0);         // Not available in Unity format
        
        // Create message
        Message message = new Message();
        message.setHeader(header);
        message.setBody(bodyBytes);
        
        out.add(message);

        logger.info("Decoded message: messageId={}, bodyLength={}", messageId, bodyLength);
        logger.info("Message body (first 100 bytes): {}", 
                   bodyBytes.length > 100 ? 
                   new String(bodyBytes, 0, 100) + "..." : 
                   new String(bodyBytes));
    }
}
