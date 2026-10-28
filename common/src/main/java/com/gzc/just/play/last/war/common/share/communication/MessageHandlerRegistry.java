package com.gzc.just.play.last.war.common.share.communication;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 消息处理器注册表
 */
public class MessageHandlerRegistry {
    
    private static final Map<String, MessageHandler> handlers = new ConcurrentHashMap<>();
    
    /**
     * 注册消息处理器
     */
    public static void registerHandler(String messageType, MessageHandler handler) {
        handlers.put(messageType, handler);
    }
    
    /**
     * 获取消息处理器
     */
    public static MessageHandler getHandler(String messageType) {
        return handlers.get(messageType);
    }
    
    /**
     * 移除消息处理器
     */
    public static void removeHandler(String messageType) {
        handlers.remove(messageType);
    }
}
