package com.lastwar.centralserver.netty;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gzc.just.play.last.war.common.message.Message;
import com.gzc.just.play.last.war.common.net.MessageDecoder;
import com.gzc.just.play.last.war.common.net.MessageEncoder;
import com.lastwar.centralserver.message.*;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * CentralServer的消息处理器
 */
@Component
@Slf4j
public class CentralServerHandler extends SimpleChannelInboundHandler<Message> {
    
    @Autowired
    private ServerRegistry serverRegistry;
    
    private final ObjectMapper objectMapper = new ObjectMapper();
    
    private final Map<String, ServerConnection> connections = new ConcurrentHashMap<>();
    
    @Override
    protected void channelRead0(ChannelHandlerContext ctx, Message msg) throws Exception {
        log.info("Received message: {}", msg);
        
        // 识别连接类型并添加到连接池
        String connectionId = identifyConnection(ctx, msg);
        if (connectionId != null && !connections.containsKey(connectionId)) {
            connections.put(connectionId, new ServerConnection(ctx, connectionId));
            log.info("New server registered: {}", connectionId);
        }
        
        switch (msg.getMessageId()) {
            case CS2CSMessageId.CS2CS_ASK_REGISTER:
                handleRegisterRequest(ctx, msg);
                break;
                
            case CS2CSMessageId.CS2CS_NOTIFY_SERVER_STATUS:
                handleServerStatusNotification(ctx, msg);
                break;
                
            case CS2CSMessageId.CS2CS_NOTIFY_USER_DATA:
                handleUserDataNotification(ctx, msg);
                break;
                
            default:
                log.warn("Unknown message ID: {}", msg.getMessageId());
                break;
        }
    }
    
    @Override
    public void channelActive(ChannelHandlerContext ctx) throws Exception {
        log.info("New connection established: {}", ctx.channel().remoteAddress());
        super.channelActive(ctx);
    }
    
    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        // 从连接池中移除
        connections.entrySet().removeIf(entry -> entry.getValue().getContext().equals(ctx));
        
        log.info("Connection closed: {}", ctx.channel().remoteAddress());
        super.channelInactive(ctx);
    }
    
    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
        log.error("Exception occurred in connection: {}", ctx.channel().remoteAddress(), cause);
        ctx.close();
    }
    
    /**
     * 识别连接类型
     */
    private String identifyConnection(ChannelHandlerContext ctx, Message msg) {
        try {
            String json = objectMapper.writeValueAsString(msg.getBody());
            Map<String, Object> data = objectMapper.readValue(json, Map.class);
            
            String serverType = (String) data.get("serverType");
            String serverId = (String) data.get("serverId");
            
            if (serverType != null && serverId != null) {
                return serverType + ":" + serverId;
            }
        } catch (Exception e) {
            log.error("Error identifying connection", e);
        }
        return null;
    }
    
    /**
     * 处理注册请求
     */
    private void handleRegisterRequest(ChannelHandlerContext ctx, Message msg) {
        try {
            String json = new String(msg.getBody());
            Map<String, Object> registerData = objectMapper.readValue(json, Map.class);
            
            String serverType = (String) registerData.get("serverType");
            String serverId = (String) registerData.get("serverId");
            String host = (String) registerData.get("host");
            Integer port = (Integer) registerData.get("port");
            
            // 注册服务器
            serverRegistry.registerServer(serverType, serverId, host, port);
            
            // 返回注册成功响应
            Map<String, Object> response = new HashMap<>();
            response.put("result", 0);
            response.put("message", "注册成功");
            
            ctx.writeAndFlush(new Message(CS2CSMessageId.CS2CS_ASK_REGISTER_RET, 
                objectMapper.writeValueAsBytes(response)));
                
        } catch (Exception e) {
            log.error("Error handling register request", e);
            
            // 返回错误响应
            Map<String, Object> response = new HashMap<>();
            response.put("result", 500);
            response.put("message", "服务器内部错误");
            
            try {
                ctx.writeAndFlush(new Message(CS2CSMessageId.CS2CS_ASK_REGISTER_RET, 
                    objectMapper.writeValueAsBytes(response)));
            } catch (JsonProcessingException jsonEx) {
                log.error("Error writing error response", jsonEx);
            }
        }
    }
    
    /**
     * 处理服务器状态通知
     */
    private void handleServerStatusNotification(ChannelHandlerContext ctx, Message msg) {
        try {
            String json = new String(msg.getBody());
            Map<String, Object> statusData = objectMapper.readValue(json, Map.class);
            
            String serverType = (String) statusData.get("serverType");
            String serverId = (String) statusData.get("serverId");
            String status = (String) statusData.get("status");
            
            // 更新服务器状态
            serverRegistry.updateServerStatus(serverType, serverId, status);
            
            log.info("Server status updated: {}:{} = {}", serverType, serverId, status);
                
        } catch (Exception e) {
            log.error("Error handling server status notification", e);
        }
    }
    
    /**
     * 处理用户数据通知
     */
    private void handleUserDataNotification(ChannelHandlerContext ctx, Message msg) {
        try {
            String json = new String(msg.getBody());
            Map<String, Object> userData = objectMapper.readValue(json, Map.class);
            
            String userId = (String) userData.get("userId");
            String serverType = (String) userData.get("targetServerType");
            String data = (String) userData.get("data");
            
            // 转发用户数据到目标服务器
            serverRegistry.forwardUserData(userId, serverType, data);
            
            log.info("User data forwarded: {} -> {} -> {}", userId, serverType, data);
                
        } catch (Exception e) {
            log.error("Error handling user data notification", e);
        }
    }
    
    /**
     * 服务器连接信息
     */
    private static class ServerConnection {
        private final ChannelHandlerContext context;
        private final String connectionId;
        
        public ServerConnection(ChannelHandlerContext context, String connectionId) {
            this.context = context;
            this.connectionId = connectionId;
        }
        
        public ChannelHandlerContext getContext() {
            return context;
        }
        
        public String getConnectionId() {
            return connectionId;
        }
    }
}