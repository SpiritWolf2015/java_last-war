package com.lastwar.gateserver.login;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gzc.just.play.last.war.common.message.Message;
import com.gzc.just.play.last.war.gate.session.SessionManager;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * 简化的处理客户端登录请求的处理器
 */
@Component
public class SimpleLoginHandler extends SimpleChannelInboundHandler<Message> {
    private static final Logger log = LoggerFactory.getLogger(SimpleLoginHandler.class);
    
    private com.gzc.just.play.last.war.gate.login.LoginServerManager loginServerManager;
    
    private SessionManager sessionManager;
    
    private final ObjectMapper objectMapper = new ObjectMapper();
    
    @Override
    public void channelRead0(ChannelHandlerContext ctx, Message msg) throws Exception {
        switch (msg.getMessageId()) {
            case 1001: // 假设1001是客户端登录请求的消息ID
                handleClientLoginRequest(ctx, msg);
                break;
            default:
                log.debug("Ignoring non-login message: {}", msg.getMessageId());
                break;
        }
    }
    
    /**
     * 处理客户端登录请求
     */
    private void handleClientLoginRequest(ChannelHandlerContext ctx, Message msg) {
        try {
            // 解析客户端登录请求
            ClientLoginRequest loginRequest = objectMapper.readValue(msg.getBody(), ClientLoginRequest.class);
            
            // 创建简单的消息对象发送给LoginServer
            com.gzc.just.play.last.war.gate.login.LoginServerManager.GS2LSAskLogin serverLoginRequest = 
                new com.gzc.just.play.last.war.gate.login.LoginServerManager.GS2LSAskLogin();
            
            // 设置基本属性
            try {
                java.lang.reflect.Field usernameField = serverLoginRequest.getClass().getDeclaredField("username");
                java.lang.reflect.Field passwordField = serverLoginRequest.getClass().getDeclaredField("password");
                java.lang.reflect.Field clientVersionField = serverLoginRequest.getClass().getDeclaredField("clientVersion");
                java.lang.reflect.Field deviceIdField = serverLoginRequest.getClass().getDeclaredField("deviceId");
                java.lang.reflect.Field serverIdField = serverLoginRequest.getClass().getDeclaredField("serverId");
                java.lang.reflect.Field clientIpField = serverLoginRequest.getClass().getDeclaredField("clientIp");
                java.lang.reflect.Field timestampField = serverLoginRequest.getClass().getDeclaredField("timestamp");
                
                usernameField.setAccessible(true);
                passwordField.setAccessible(true);
                clientVersionField.setAccessible(true);
                deviceIdField.setAccessible(true);
                serverIdField.setAccessible(true);
                clientIpField.setAccessible(true);
                timestampField.setAccessible(true);
                
                usernameField.set(serverLoginRequest, loginRequest.getUsername());
                passwordField.set(serverLoginRequest, loginRequest.getPassword());
                clientVersionField.set(serverLoginRequest, loginRequest.getClientVersion());
                deviceIdField.set(serverLoginRequest, loginRequest.getDeviceId());
                serverIdField.set(serverLoginRequest, loginRequest.getServerId());
                clientIpField.set(serverLoginRequest, ctx.channel().remoteAddress().toString());
                timestampField.set(serverLoginRequest, System.currentTimeMillis());
                
                // 发送登录请求到LoginServer
                loginServerManager.sendMessage(serverLoginRequest, 
                    com.gzc.just.play.last.war.gate.login.LoginServerManager.GS2LSMessageId.GS2LS_ASK_LOGIN);
                
                // 存储客户端通道，用于后续发送登录响应
                com.gzc.just.play.last.war.gate.session.ClientSession clientSession = 
                    new com.gzc.just.play.last.war.gate.session.ClientSession(0, ctx.channel());
                
                log.info("Forwarded login request for user {} to LoginServer", loginRequest.getUsername());
            } catch (Exception e) {
                log.error("Error creating login request", e);
            }
        } catch (Exception e) {
            log.error("Error handling client login request", e);
            
            // 返回错误响应
            try {
                // 创建错误响应
                String errorResponse = "{\"result\":500,\"errorMessage\":\"服务器内部错误\"}";
                byte[] errorResponseBytes = errorResponse.getBytes(StandardCharsets.UTF_8);
                
                Message responseMsg = new Message(1002, errorResponseBytes); // 客户端登录响应消息ID
                responseMsg.setSequence(msg.getSequence());
                responseMsg.setTimestamp(System.currentTimeMillis());
                
                ctx.writeAndFlush(responseMsg);
            } catch (Exception ex) {
                log.error("Error sending error response", ex);
            }
        }
    }
    
    /**
     * 客户端登录请求
     */
    public static class ClientLoginRequest {
        private String username;
        private String password;
        private String clientVersion;
        private String deviceId;
        private int serverId;
        
        // Getters and Setters
        public String getUsername() {
            return username;
        }
        
        public void setUsername(String username) {
            this.username = username;
        }
        
        public String getPassword() {
            return password;
        }
        
        public void setPassword(String password) {
            this.password = password;
        }
        
        public String getClientVersion() {
            return clientVersion;
        }
        
        public void setClientVersion(String clientVersion) {
            this.clientVersion = clientVersion;
        }
        
        public String getDeviceId() {
            return deviceId;
        }
        
        public void setDeviceId(String deviceId) {
            this.deviceId = deviceId;
        }
        
        public int getServerId() {
            return serverId;
        }
        
        public void setServerId(int serverId) {
            this.serverId = serverId;
        }
    }
}