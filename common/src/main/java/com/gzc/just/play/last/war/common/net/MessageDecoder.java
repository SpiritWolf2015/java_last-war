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
    private com.gzc.just.play.last.war.common.serializer.MessageSerializer messageSerializer;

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
        
        if (in.readableBytes() < HEADER_LENGTH) {
            return;  // Not enough data for message ID
        }

        in.markReaderIndex();
        
        // Read message ID
        int messageId = in.order(BYTE_ORDER).readInt();
        
        // We need to determine message length
        // This is tricky because Unity client doesn't send length in header
        // We'll need to implement a custom solution
        
        // For now, let's check if this is a known message type
        // In a complete implementation, we would have a way to determine message length
        // based on message type or use a length-prefix framing protocol
        
        // As a temporary solution, we'll read all available bytes as message body
        int bodyLength = in.readableBytes();
        
        // Limit message size to prevent memory issues
        if (bodyLength > MAX_MESSAGE_SIZE) {
            logger.warn("Message too large: {}, messageId: {}", bodyLength, messageId);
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

        if (logger.isDebugEnabled()) {
            logger.debug("Decoded message: messageId={}, bodyLength={}", messageId, bodyLength);
        }
    }
}
