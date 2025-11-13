package com.gzc.just.play.last.war.common.net;

import com.gzc.just.play.last.war.common.message.Message;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToByteEncoder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteOrder;

/**
 * Message encoder compatible with Unity client protocol.
 * Encodes messages in the format expected by Unity client: [4-byte message ID][message body]
 */
public class MessageEncoder extends MessageToByteEncoder<Message> {
    private static final Logger logger = LoggerFactory.getLogger(MessageEncoder.class);

    private static final ByteOrder BYTE_ORDER = ByteOrder.LITTLE_ENDIAN;
    
    // Use ProtobufMessageSerializer if available, otherwise use default
    private com.gzc.just.play.last.war.common.serializer.MessageSerializer messageSerializer;

    public MessageEncoder() {
        // Try to get ProtobufMessageSerializer if available
        try {
            Class<?> clazz = Class.forName("com.gzc.just.play.last.war.common.serializer.ProtobufMessageSerializer");
            this.messageSerializer = (com.gzc.just.play.last.war.common.serializer.MessageSerializer) 
                clazz.getDeclaredConstructor().newInstance();
        } catch (Exception e) {
            logger.warn("ProtobufMessageSerializer not available, using default serialization");
            this.messageSerializer = null;
        }
    }

    @Override
    protected void encode(ChannelHandlerContext ctx, Message message, ByteBuf out) throws Exception {
        // Get message ID and body
        int messageId = message.getMessageId();
        byte[] body;
        
        // If message body is an object, serialize it first
        if (message.getBody() != null && message.getBody().getClass().isArray()) {
            // Body is already byte array
            body = (byte[]) message.getBody();
        } else if (message.getBody() != null && messageSerializer != null) {
            // Serialize object using our message serializer
            body = messageSerializer.serializeToBytes(message.getBody());
        } else {
            // Convert object to JSON and then to bytes
            body = message.getBodyAsString().getBytes("UTF-8");
        }
        
        // Write in Unity client expected format: [4-byte message ID][message body]
        out.order(BYTE_ORDER).writeInt(messageId);
        
        if (body != null && body.length > 0) {
            out.writeBytes(body);
        }

        if (logger.isDebugEnabled()) {
            logger.debug("Encoded message: messageId={}, bodyLength={}", messageId, 
                       body != null ? body.length : 0);
        }
    }
}
