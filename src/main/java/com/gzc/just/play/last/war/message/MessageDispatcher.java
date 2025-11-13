package com.gzc.just.play.last.war.message;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 娑堟伅鍒嗗彂鍣?
 */
@Component
public class MessageDispatcher {
    private static final Logger logger = LoggerFactory.getLogger(MessageDispatcher.class);
    
    private final Map<Integer, MessageHandler> handlers = new ConcurrentHashMap<>();
    
    /**
     * 娉ㄥ唽娑堟伅澶勭悊鍣?
     */
    public void register(int messageId, MessageHandler handler) {
        handlers.put(messageId, handler);
        logger.debug("Registered message handler: id={}, handler={}", messageId, handler.getClass().getSimpleName());
    }
    
    /**
     * 鍒嗗彂娑堟伅
     */
    public void dispatch(int messageId, Object context, byte[] data) {
        MessageHandler handler = handlers.get(messageId);
        if (handler != null) {
            try {
                handler.handle(context, data);
            } catch (Exception e) {
                logger.error("Handle message error: id={}", messageId, e);
            }
        } else {
            logger.warn("No handler found for message: id={}", messageId);
        }
    }
    
    /**
     * 绉婚櫎娑堟伅澶勭悊鍣?
     */
    public void unregister(int messageId) {
        MessageHandler handler = handlers.remove(messageId);
        if (handler != null) {
            logger.debug("Unregistered message handler: id={}, handler={}", 
                       messageId, handler.getClass().getSimpleName());
        }
    }
}
