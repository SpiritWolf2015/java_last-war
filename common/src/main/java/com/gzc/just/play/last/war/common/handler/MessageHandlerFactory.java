package com.gzc.just.play.last.war.common.handler;

import com.gzc.just.play.last.war.common.serializer.MessageSerializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.ServiceLoader;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * 消息处理器工厂
 * 负责创建和初始化消息处理器
 */
public class MessageHandlerFactory {
    private static final Logger logger = LoggerFactory.getLogger(MessageHandlerFactory.class);
    
    // 消息路由器缓存
    private static final ConcurrentMap<String, MessageRouter> routerCache = new ConcurrentHashMap<>();
    
    /**
     * 创建并初始化消息路由器
     * @param messageSerializer 消息序列化器
     * @return 初始化后的消息路由器
     */
    public static MessageRouter createRouter(MessageSerializer messageSerializer) {
        String serializerKey = messageSerializer.getClass().getName();
        
        // 检查缓存
        MessageRouter router = routerCache.get(serializerKey);
        if (router != null) {
            return router;
        }
        
        // 创建新的路由器
        router = new MessageRouter(messageSerializer);
        
        // 自动发现并注册处理器
        List<MessageHandler<?>> handlers = discoverHandlers();
        for (MessageHandler<?> handler : handlers) {
            router.registerHandler(handler);
        }
        
        // 缓存路由器
        routerCache.put(serializerKey, router);
        
        logger.info("Created message router with {} handlers", router.getHandlerCount());
        return router;
    }
    
    /**
     * 使用ServiceLoader自动发现消息处理器
     * @return 发现的处理器列表
     */
    private static List<MessageHandler<?>> discoverHandlers() {
        List<MessageHandler<?>> handlers = new ArrayList<>();
        
        try {
            // 使用ServiceLoader自动发现实现了MessageHandler接口的类
            ServiceLoader<MessageHandler> loader = ServiceLoader.load(MessageHandler.class);
            
            for (MessageHandler handler : loader) {
                handlers.add(handler);
                logger.info("Discovered message handler: {}", handler.getName());
            }
        } catch (Exception e) {
            logger.error("Error discovering message handlers", e);
        }
        
        return handlers;
    }
    
    /**
     * 清除路由器缓存
     */
    public static void clearCache() {
        routerCache.clear();
    }
}