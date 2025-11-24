package com.gzc.just.play.last.war.common.scanner;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.handler.VirtualThreadServerFramework;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/**
 * 消息处理器扫描器
 * 自动扫描带有@MessageHandler注解的类并注册到框架中
 */
@Component
public class MessageHandlerScanner {
    private static final Logger logger = LoggerFactory.getLogger(MessageHandlerScanner.class);
    
    @Autowired
    private ApplicationContext applicationContext;
    
    /**
     * 服务器类型到MessageHandler.ServerType的映射
     */
    private static final Map<VirtualThreadServerFramework.ServerType, MessageHandler.ServerType> SERVER_TYPE_MAP = new HashMap<>();
    
    static {
        SERVER_TYPE_MAP.put(VirtualThreadServerFramework.ServerType.GATE_SERVER, MessageHandler.ServerType.GATE_SERVER);
        SERVER_TYPE_MAP.put(VirtualThreadServerFramework.ServerType.LOGIN_SERVER, MessageHandler.ServerType.LOGIN_SERVER);
        SERVER_TYPE_MAP.put(VirtualThreadServerFramework.ServerType.BALANCE_SERVER, MessageHandler.ServerType.BALANCE_SERVER);
        SERVER_TYPE_MAP.put(VirtualThreadServerFramework.ServerType.CENTRAL_SERVER, MessageHandler.ServerType.CENTRAL_SERVER);
        SERVER_TYPE_MAP.put(VirtualThreadServerFramework.ServerType.SCENE_SERVER, MessageHandler.ServerType.SCENE_SERVER);
        SERVER_TYPE_MAP.put(VirtualThreadServerFramework.ServerType.TEST_CLIENT, MessageHandler.ServerType.TEST_CLIENT);
    }
    
    @PostConstruct
    public void scanAndRegister() {
        logger.info("Starting message handler scanning...");
        
        // 获取所有带有@MessageHandler注解的SimpleMessageHandler实例
        Collection<SimpleMessageHandler> handlers = 
            applicationContext.getBeansOfType(SimpleMessageHandler.class).values();
        
        Map<MessageHandler.ServerType, Map<String, SimpleMessageHandler>> handlersByServerType = new HashMap<>();
        
        // 按服务器类型分组
        for (SimpleMessageHandler handler : handlers) {
            MessageHandler annotation = handler.getClass().getAnnotation(MessageHandler.class);
            if (annotation != null) {
                MessageHandler.ServerType[] serverTypes = annotation.serverTypes();
                
                // 如果没有指定服务器类型，则适用于所有服务器类型
                if (serverTypes.length == 0) {
                    serverTypes = MessageHandler.ServerType.values();
                }
                
                for (MessageHandler.ServerType serverType : serverTypes) {
                    handlersByServerType.computeIfAbsent(serverType, k -> new HashMap<>())
                        .put(handler.getName(), handler);
                }
            }
        }
        
        // 打印扫描结果
        for (Map.Entry<MessageHandler.ServerType, Map<String, SimpleMessageHandler>> entry : handlersByServerType.entrySet()) {
            logger.info("Found {} handlers for server type: {}", entry.getValue().size(), entry.getKey());
        }
        
        // 存储扫描结果供后续使用
        this.handlersByServerType = handlersByServerType;
    }
    
    private Map<MessageHandler.ServerType, Map<String, SimpleMessageHandler>> handlersByServerType;
    
    /**
     * 获取适用于指定服务器类型的处理器
     * @param serverType 服务器类型
     * @return 处理器映射表
     */
    public Map<String, SimpleMessageHandler> getHandlersForServerType(VirtualThreadServerFramework.ServerType serverType) {
        MessageHandler.ServerType mappedType = SERVER_TYPE_MAP.get(serverType);
        if (mappedType == null) {
            logger.warn("Unknown server type: {}", serverType);
            return new HashMap<>();
        }
        
        Map<String, SimpleMessageHandler> handlers = handlersByServerType.get(mappedType);
        return handlers != null ? handlers : new HashMap<>();
    }
    
    /**
     * 注册适用于指定服务器类型的处理器到框架
     * @param serverType 服务器类型
     * @param framework 框架实例
     */
    public void registerHandlersForServerType(VirtualThreadServerFramework.ServerType serverType, 
                                            VirtualThreadServerFramework framework) {
        Map<String, SimpleMessageHandler> handlers = getHandlersForServerType(serverType);
        
        for (SimpleMessageHandler handler : handlers.values()) {
            framework.registerHandler(handler);
            logger.debug("Registered handler: {} for server type: {}", handler.getName(), serverType.getName());
        }
        
        logger.info("Registered {} handlers for server type: {}", handlers.size(), serverType.getName());
    }
}