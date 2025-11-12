package com.lastwar.balanceserver.netty;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gzc.just.play.last.war.common.message.Message;
import com.gzc.just.play.last.war.common.net.MessageDecoder;
import com.gzc.just.play.last.war.common.net.MessageEncoder;
import com.lastwar.balanceserver.message.*;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * BalanceServer的消息处理器
 */
@Component
@Slf4j
public class BalanceServerHandler extends SimpleChannelInboundHandler<Message> {
    
    @Autowired
    private LoadBalancer loadBalancer;
    
    private final ObjectMapper objectMapper = new ObjectMapper();
    
    private final Map<String, ClientConnection> clientConnections = new HashMap<>();
    
    @Override
    protected void channelRead0(ChannelHandlerContext ctx, Message msg) throws Exception {
        log.info("Received message: {}", msg);
        
        // 识别连接并添加到连接池
        String clientId = identifyClient(ctx);
        if (clientId != null && !clientConnections.containsKey(clientId)) {
            clientConnections.put(clientId, new ClientConnection(ctx, clientId));
            log.info("New client connected: {}", clientId);
        }
        
        switch (msg.getMessageId()) {
            case C2BSMessageId.C2BS_ASK_SERVER:
                handleServerRequest(ctx, msg);
                break;
                
            case C2BSMessageId.C2BS_NOTIFY_CONNECTION:
                handleConnectionNotification(ctx, msg);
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
        clientConnections.entrySet().removeIf(entry -> entry.getValue().getContext().equals(ctx));
        
        log.info("Connection closed: {}", ctx.channel().remoteAddress());
        super.channelInactive(ctx);
    }
    
    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
        log.error("Exception occurred in connection: {}", ctx.channel().remoteAddress(), cause);
        ctx.close();
    }
    
    /**
     * 识别客户端连接
     */
    private String identifyClient(ChannelHandlerContext ctx) {
        // 简化实现：使用IP+端口作为客户端ID
        // 实际实现中应该从连接握手消息中获取
        return ctx.channel().remoteAddress().toString();
    }
    
    /**
     * 处理服务器请求
     */
    private void handleServerRequest(ChannelHandlerContext ctx, Message msg) {
        try {
            String json = new String(msg.getBody());
            Map<String, Object> requestData = objectMapper.readValue(json, Map.class);
            
            String groupType = (String) requestData.get("groupType");
            
            // 获取最佳服务器
            LoadBalancer.ServerInfo selectedServer = loadBalancer.getNextServer(groupType);
            
            // 返回服务器信息
            Map<String, Object> response = new HashMap<>();
            
            if (selectedServer != null) {
                response.put("result", 0);
                response.put("message", "获取服务器成功");
                response.put("serverId", selectedServer.getServerId());
                response.put("host", selectedServer.getHost());
                response.put("port", selectedServer.getPort());
            } else {
                response.put("result", 404);
                response.put("message", "没有可用的服务器");
            }
            
            ctx.writeAndFlush(new Message(BS2CMessageId.BS2C_ASK_SERVER_RET, 
                objectMapper.writeValueAsBytes(response)));
                
        } catch (Exception e) {
            log.error("Error handling server request", e);
            
            // 返回错误响应
            Map<String, Object> response = new HashMap<>();
            response.put("result", 500);
            response.put("message", "服务器内部错误");
            
            ctx.writeAndFlush(new Message(BS2CMessageId.BS2C_ASK_SERVER_RET, 
                objectMapper.writeValueAsBytes(response)));
        }
    }
    
    /**
     * 处理连接通知
     */
    private void handleConnectionNotification(ChannelHandlerContext ctx, Message msg) {
        try {
            String json = new String(msg.getBody());
            Map<String, Object> connData = objectMapper.readValue(json, Map.class);
            
            String serverId = (String) connData.get("serverId");
            String action = (String) connData.get("action");
            
            // 更新负载均衡器中的服务器状态
            if ("connect".equals(action)) {
                loadBalancer.updateServerStatus(serverId, true);
            } else if ("disconnect".equals(action)) {
                loadBalancer.updateServerStatus(serverId, false);
            }
            
            log.info("Server connection updated: {} = {}", serverId, action);
                
        } catch (Exception e) {
            log.error("Error handling connection notification", e);
        }
    }
    
    /**
     * 客户端连接信息
     */
    private static class ClientConnection {
        private final ChannelHandlerContext context;
        private final String clientId;
        
        public ClientConnection(ChannelHandlerContext context, String clientId) {
            this.context = context;
            this.clientId = clientId;
        }
        
        public ChannelHandlerContext getContext() {
            return context;
        }
        
        public String getClientId() {
            return clientId;
        }
    }
}