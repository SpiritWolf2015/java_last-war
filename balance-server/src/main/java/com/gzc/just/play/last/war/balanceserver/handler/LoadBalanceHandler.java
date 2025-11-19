package com.gzc.just.play.last.war.balanceserver.handler;

import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.serializer.ProtobufDeserializer;
import com.gzc.just.play.last.war.common.serializer.MessageDeserializer;
import com.gzc.just.play.last.war.balanceserver.manager.ServerManager;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 负载均衡处理器
 * 处理负载均衡相关的消息，如获取最少负载的服务器
 */
@Component
public class LoadBalanceHandler implements SimpleMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(LoadBalanceHandler.class);
    
    @Autowired
    private ServerManager serverManager;
    
    private static final int LOAD_BALANCE = 2002;
    
    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        // 从消息中解析服务器类型（可选）
        String serverType = extractServerType(message);
        
        // 获取最少负载的服务器
        Map<String, Object> serverInfo;
        if (serverType != null && !serverType.trim().isEmpty()) {
            // 获取指定类型的最少负载服务器
            serverInfo = serverManager.getLeastLoadedServerByType(serverType);
            logger.info("Client requested least loaded server of type: {}", serverType);
        } else {
            // 获取任意类型的最少负载服务器
            serverInfo = serverManager.getLeastLoadedServer();
            logger.info("Client requested least loaded server of any type");
        }
        
        // 发送负载均衡响应
        if (serverInfo != null) {
            sendLoadBalanceResponse(ctx, serverInfo, true, "Server selected successfully");
            logger.info("Selected server: {} ({})", 
                       serverInfo.get("serverId"), serverInfo.get("serverName"));
        } else {
            sendLoadBalanceResponse(ctx, null, false, "No suitable server available");
            logger.warn("No suitable server available for request");
        }
    }
    
    private String extractServerType(Object message) {
        // 实际实现中应该从消息对象中解析服务器类型
        // 这里返回示例值
        return "scene"; // 示例：默认返回场景服务器类型
    }
    
    private void sendLoadBalanceResponse(ChannelHandlerContext ctx, Map<String, Object> serverInfo, 
                                        boolean success, String message) {
        // 实际实现中应该构造并发送负载均衡响应消息
        logger.info("Sending load balance response: success={}, message={}", success, message);
        
        // 示例：打印服务器信息内容（实际实现中应该将信息序列化为响应消息）
        if (success && serverInfo != null) {
            logger.debug("Selected server info:");
            logger.debug("Server ID: {}", serverInfo.get("serverId"));
            logger.debug("Server Name: {}", serverInfo.get("serverName"));
            logger.debug("Server Type: {}", serverInfo.get("serverType"));
            logger.debug("Server Host: {}", serverInfo.get("host"));
            logger.debug("Server Port: {}", serverInfo.get("port"));
            logger.debug("Current Load: {}", serverInfo.get("load"));
            logger.debug("Max Load: {}", serverInfo.get("maxLoad"));
        }
    }

    @Override
    public int getMessageId() {
        return LOAD_BALANCE;
    }
    
    @Override
    public String getName() {
        return "LoadBalanceHandler";
    }
    
    @Override
    public MessageDeserializer getDeserializer() {
        // 返回反序列化器
        return new ProtobufDeserializer<>(Object.class, LOAD_BALANCE, bytes -> {
            // 实际实现中应该根据具体的消息类型进行反序列化
            // 这里只是示例，返回null
            return null;
        });
    }
    
    @Override
    public Logger getLogger() {
        return logger;
    }
}