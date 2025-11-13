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
 * æ¶æ¯è§£ç å?
 * å°å­èæµè§£ç ä¸ºMessageå¯¹è±¡
 */
public class MessageDecoder extends ByteToMessageDecoder {
    private static final Logger logger = LoggerFactory.getLogger(MessageDecoder.class);
    
    // æ¶æ¯å¤´åºå®é¿åº¦ï¼æ¶æ¯ID(4) + é¿åº¦(4) + ä¼è¯ID(4) + åºåå?4) + æ¶é´æ?8) + æ©å±(4) = 28å­è
    private static final int HEADER_LENGTH = 28;
    
    // Unityå®¢æ·ç«¯ä½¿ç¨å°ç«¯å­èåºï¼è¿éä¹ä½¿ç¨å°ç«¯åºä¿æä¸è?
    private static final ByteOrder BYTE_ORDER = ByteOrder.LITTLE_ENDIAN;
    
    @Override
    protected void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) throws Exception {
        // æ£æ¥æ¯å¦æè¶³å¤çæ°æ®è¯»åæ¶æ¯å¤´
        if (in.readableBytes() < HEADER_LENGTH) {
            return;
        }
        
        // æ è®°è¯»æéä½ç½?
        in.markReaderIndex();
        
        // è¯»åæ¶æ¯å¤?- ä½¿ç¨å°ç«¯å­èåº?
        int messageId = in.order(BYTE_ORDER).readInt();
        int length = in.order(BYTE_ORDER).readInt();
        int sessionId = in.order(BYTE_ORDER).readInt();
        int sequence = in.order(BYTE_ORDER).readInt();
        long timestamp = in.order(BYTE_ORDER).readLong();
        int ext = in.order(BYTE_ORDER).readInt();
        
        // æ£æ¥æ¶æ¯é¿åº¦æ¯å¦ææ?
        if (length < 0 || length > 1024 * 1024) { // éå¶æå¤§æ¶æ¯ä¸º1MB
            logger.warn("Invalid message length: {}, messageId: {}, sessionId: {}", 
                       length, messageId, sessionId);
            in.resetReaderIndex();
            return;
        }
        
        // æ£æ¥æ¯å¦æè¶³å¤çæ°æ®è¯»åæ¶æ¯ä½
        if (in.readableBytes() < length) {
            in.resetReaderIndex();
            return;
        }
        
        // è¯»åæ¶æ¯ä½?- ä¿æå°ç«¯åº?
        byte[] body = new byte[length];
        in.order(BYTE_ORDER).readBytes(body);
        
        // åå»ºæ¶æ¯å¤?
        MessageHeader header = new MessageHeader();
        header.setMessageId(messageId);
        header.setLength(length);
        header.setSessionId(sessionId);
        header.setSequence(sequence);
        header.setTimestamp(timestamp);
        header.setExt(ext);
        
        // åå»ºæ¶æ¯
        Message message = new Message();
        message.setHeader(header);
        message.setBody(body);
        
        // æ·»å å°è¾åºåè¡?
        out.add(message);
        
        if (logger.isDebugEnabled()) {
            logger.debug("Decoded message: messageId={}, length={}, sessionId={}", 
                       messageId, length, sessionId);
        }
    }
}
