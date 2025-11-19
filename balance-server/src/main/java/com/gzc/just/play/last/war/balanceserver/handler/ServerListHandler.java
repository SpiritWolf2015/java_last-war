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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 服务器列表处理器
 * 处理获取服务器列表的消息
 */
@Component
public class ServerListHandler implements SimpleMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(ServerListHandler.class);
    
    @Autowired
    private ServerManager serverManager;
    
    private static final int SERVER_LIST = 2003;
    
    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        // 从消息中解析服务器类型（可选）
        String serverType = extractServerType(message);
        
        // 获取服务器列表
        List<Map<String, Object>> serverList;
        if (serverType != null && !serverType.trim().isEmpty()) {
            // 获取指定类型的服务器列表
            serverList = serverManager.getServersByType(serverType);
            logger.info("Client requested server list of type: {}", serverType);
        } else {
            // 获取所有服务器的列表
            List<ServerManager.ServerInfo> serverInfoList = serverManager.getAllServers();
            // 转换为Map列表
            serverList = new ArrayList<>();
            for (ServerManager.ServerInfo serverInfo : serverInfoList) {
                Map<String, Object> serverMap = new HashMap<>();
                serverMap.put("serverId", serverInfo.getServerId());
                serverMap.put("serverName", serverInfo.getServerName());
                serverMap.put("serverType", serverInfo.getServerType());
                serverMap.put("host", serverInfo.getHost());
                serverMap.put("port", serverInfo.getPort());
                serverMap.put("load", serverInfo.getCurrentLoad());
                serverMap.put("maxLoad", serverInfo.getMaxLoad());
                serverMap.put("status", serverInfo.getStatus());
                serverMap.put("registerTime", serverInfo.getRegisterTime());
                serverMap.put("lastHeartbeatTime", serverInfo.getLastHeartbeatTime());
                serverMap.put("loadPercentage", serverInfo.getLoadPercentage());
                serverList.add(serverMap);
            }
            logger.info("Client requested all server list");
        }
        
        // 发送服务器列表响应
        sendServerListResponse(ctx, serverList, true, "Server list retrieved successfully");
        
        logger.info("Returning {} servers in the list", serverList.size());
    }
    
    private String extractServerType(Object message) {
        // 实际实现中应该从消息对象中解析服务器类型
        // 这里返回null表示获取所有服务器
        return null;
    }
    
    private void sendServerListResponse(ChannelHandlerContext ctx, List<Map<String, Object>> serverList, 
                                      boolean success, String message) {
        // 实际实现中应该构造并发送服务器列表响应消息
        logger.info("Sending server list response: success={}, message={}, serverCount={}", 
                   success, message, serverList.size());
        
        // 示例：打印服务器列表内容（实际实现中应该将列表序列化为响应消息）
        if (success && !serverList.isEmpty()) {
            logger.debug("Server list content:");
            for (Map<String, Object> server : serverList) {
                logger.debug("Server ID: {}, Name: {}, Type: {}, Status: {}, Load: {}/{}", 
                           server.get("serverId"), 
                           server.get("serverName"), 
                           server.get("serverType"), 
                           server.get("status"), 
                           server.get("load"), 
                           server.get("maxLoad"));
            }
        }
    }

    @Override
    public int getMessageId() {
        return SERVER_LIST;
    }
    
    @Override
    public String getName() {
        return "ServerListHandler";
    }
    
    @Override
    public MessageDeserializer getDeserializer() {
        // 返回反序列化器
        return new ProtobufDeserializer<>(Object.class, SERVER_LIST, bytes -> {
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