package com.gzc.just.play.last.war.common.net;

import com.gzc.just.play.last.war.common.message.Message;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToByteEncoder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteOrder;

/**
 * æ¶æ¯ç¼ç å?
 * å°Messageå¯¹è±¡ç¼ç ä¸ºå­èæµ
 */
public class MessageEncoder extends MessageToByteEncoder<Message> {
    private static final Logger logger = LoggerFactory.getLogger(MessageEncoder.class);
    
    // Unityå®¢æ·ç«¯ä½¿ç¨å°ç«¯å­èåºï¼è¿éä¹ä½¿ç¨å°ç«¯åºä¿æä¸è?
    private static final ByteOrder BYTE_ORDER = ByteOrder.LITTLE_ENDIAN;
    
    @Override
    protected void encode(ChannelHandlerContext ctx, Message message, ByteBuf out) throws Exception {
        // æ´æ°æ¶æ¯å¤´é¿åº?
        if (message.getBody() != null) {
            message.getHeader().setLength(message.getBody().length);
        } else {
            message.getHeader().setLength(0);
        }
        
        // åå¥æ¶æ¯å¤?- ä½¿ç¨å°ç«¯å­èåº?
        out.order(BYTE_ORDER).writeInt(message.getHeader().getMessageId());
        out.order(BYTE_ORDER).writeInt(message.getHeader().getLength());
        out.order(BYTE_ORDER).writeInt(message.getHeader().getSessionId());
        out.order(BYTE_ORDER).writeInt(message.getHeader().getSequence());
        out.order(BYTE_ORDER).writeLong(message.getHeader().getTimestamp());
        out.order(BYTE_ORDER).writeInt(message.getHeader().getExt());
        
        // åå¥æ¶æ¯ä½?- ä¿æå°ç«¯åº?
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
