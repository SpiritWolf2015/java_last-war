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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 服务器状态处理器
 * 处理获取服务器状态的消息
 */
@Component
public class ServerStatusHandler implements SimpleMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(ServerStatusHandler.class);
    
    @Autowired
    private ServerManager serverManager;
    
    private static final int SERVER_STATUS = 2001;
    
    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        // 从消息中解析服务器ID（如果有）
        Long serverId = extractServerId(message);
        
        // 获取服务器状态
        Map<String, Object> serverStatus;
        if (serverId != null) {
            // 获取特定服务器的状态
            serverStatus = serverManager.getServerStatus(serverId);
        } else {
            // 获取所有服务器的状态
            List<Map<String, Object>> allServerStatus = serverManager.getAllServerStatus();
            
            // 发送服务器状态响应
            sendServerStatusResponse(ctx, allServerStatus, true, "Server status retrieved successfully");
            
            logger.info("Client requested all server status, returning {} servers", allServerStatus.size());
            return;
        }
        
            // 发送服务器状态响应
            if (serverStatus != null) {
                List<Map<String, Object>> statusList = new ArrayList<>();
                statusList.add(serverStatus);
                sendServerStatusResponse(ctx, statusList, true, "Server status retrieved successfully");
                logger.info("Client requested status for server: {}", serverId);
            } else {
                sendServerStatusResponse(ctx, new ArrayList<>(), false, "Server not found: " + serverId);
                logger.warn("Client requested status for non-existent server: {}", serverId);
            }
    }
    
    private Long extractServerId(Object message) {
        // 实际实现中应该从消息对象中解析服务器ID
        // 这里返回null表示获取所有服务器的状态
        return null;
    }
    
    private void sendServerStatusResponse(ChannelHandlerContext ctx, List<Map<String, Object>> serverStatusList, 
                                        boolean success, String message) {
        // 实际实现中应该构造并发送服务器状态响应消息
        logger.info("Sending server status response: success={}, message={}, serverCount={}", 
                   success, message, serverStatusList.size());
        
        // 示例：打印服务器状态内容（实际实现中应该将状态序列化为响应消息）
        if (success && !serverStatusList.isEmpty()) {
            logger.debug("Server status content:");
            for (Map<String, Object> serverStatus : serverStatusList) {
                logger.debug("Server ID: {}, Name: {}, Type: {}, Status: {}, Load: {}", 
                           serverStatus.get("serverId"), 
                           serverStatus.get("serverName"), 
                           serverStatus.get("serverType"), 
                           serverStatus.get("status"), 
                           serverStatus.get("load"));
            }
        }
    }

    @Override
    public int getMessageId() {
        return SERVER_STATUS;
    }
    
    @Override
    public String getName() {
        return "ServerStatusHandler";
    }
    
    @Override
    public MessageDeserializer getDeserializer() {
        // 返回反序列化器
        return new ProtobufDeserializer<>(Object.class, SERVER_STATUS, bytes -> {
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