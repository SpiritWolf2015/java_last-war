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

/**
 * 处理客户端登录请求的处理器
 */
@Component
public class LoginHandler extends SimpleChannelInboundHandler<Message> {
    private static final Logger log = LoggerFactory.getLogger(LoginHandler.class);
    
    @Autowired
    private com.gzc.just.play.last.war.gate.login.LoginServerManager loginServerManager;

    @Autowired
    private SessionManager sessionManager;
    
    private final ObjectMapper objectMapper = new ObjectMapper();
    
    @Override
    protected void channelRead0(ChannelHandlerContext ctx, Message msg) throws Exception {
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
            
            // 创建GateServer到LoginServer的登录请求
            LoginServerManager.GS2LSAskLogin serverLoginRequest = new LoginServerManager.GS2LSAskLogin();
            serverLoginRequest.setUsername(loginRequest.getUsername());
            serverLoginRequest.setPassword(loginRequest.getPassword());
            serverLoginRequest.setClientVersion(loginRequest.getClientVersion());
            serverLoginRequest.setDeviceId(loginRequest.getDeviceId());
            serverLoginRequest.setServerId(loginRequest.getServerId());
            serverLoginRequest.setClientIp(ctx.channel().remoteAddress().toString());
            serverLoginRequest.setTimestamp(System.currentTimeMillis());
            
            // 发送登录请求到LoginServer
            loginServerManager.sendMessage(serverLoginRequest, com.gzc.just.play.last.war.gate.login.LoginServerManager.GS2LSMessageId.GS2LS_ASK_LOGIN);
            
            // 存储客户端通道，用于后续发送登录响应
            com.gzc.just.play.last.war.gate.session.ClientSession clientSession = 
                new com.gzc.just.play.last.war.gate.session.ClientSession(0, ctx.channel());
            clientSession.setUsername(loginRequest.getUsername());
            
            sessionManager.addPendingLoginSession(loginRequest.getUsername(), clientSession);
            
            log.info("Forwarded login request for user {} to LoginServer", loginRequest.getUsername());
        } catch (Exception e) {
            log.error("Error handling client login request", e);
            
            // 返回错误响应
            ClientLoginResponse response = new ClientLoginResponse();
            response.setResult(500);
            response.setErrorMessage("服务器内部错误");
            
            com.gzc.just.play.last.war.common.message.Message responseMsg = new com.gzc.just.play.last.war.common.message.Message();
            responseMsg.setMessageId(1002); // 假设1002是客户端登录响应的消息ID
            responseMsg.setSequence(msg.getSequence());
            responseMsg.setTimestamp(System.currentTimeMillis());
            responseMsg.setBody(objectMapper.writeValueAsString(response));
            
            ctx.writeAndFlush(responseMsg);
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
    
    /**
     * 客户端登录响应
     */
    public static class ClientLoginResponse {
        private int result;
        private long userId;
        private String token;
        private long tokenExpire;
        private String nickname;
        private int level;
        private String errorMessage;
        private String serverInfo;
        
        // Getters and Setters
        public int getResult() {
            return result;
        }
        
        public void setResult(int result) {
            this.result = result;
        }
        
        public long getUserId() {
            return userId;
        }
        
        public void setUserId(long userId) {
            this.userId = userId;
        }
        
        public String getToken() {
            return token;
        }
        
        public void setToken(String token) {
            this.token = token;
        }
        
        public long getTokenExpire() {
            return tokenExpire;
        }
        
        public void setTokenExpire(long tokenExpire) {
            this.tokenExpire = tokenExpire;
        }
        
        public String getNickname() {
            return nickname;
        }
        
        public void setNickname(String nickname) {
            this.nickname = nickname;
        }
        
        public int getLevel() {
            return level;
        }
        
        public void setLevel(int level) {
            this.level = level;
        }
        
        public String getErrorMessage() {
            return errorMessage;
        }
        
        public void setErrorMessage(String errorMessage) {
            this.errorMessage = errorMessage;
        }
        
        public String getServerInfo() {
            return serverInfo;
        }
        
        public void setServerInfo(String serverInfo) {
            this.serverInfo = serverInfo;
        }
    }
    
    /**
     * 客户端会话
     */
    public static class ClientSession {
        private io.netty.channel.Channel channel;
        private int sequence;
        private long loginTime;
        private String username;
        
        // Getters and Setters
        public io.netty.channel.Channel getChannel() {
            return channel;
        }
        
        public void setChannel(io.netty.channel.Channel channel) {
            this.channel = channel;
        }
        
        public int getSequence() {
            return sequence;
        }
        
        public void setSequence(int sequence) {
            this.sequence = sequence;
        }
        
        public long getLoginTime() {
            return loginTime;
        }
        
        public void setLoginTime(long loginTime) {
            this.loginTime = loginTime;
        }
        
        public String getUsername() {
            return username;
        }
        
        public void setUsername(String username) {
            this.username = username;
        }
    }
    
    // 消息ID常量
    public static class GS2LSMessageId {
        public static final int GS2LS_ASK_LOGIN = 20001;
        public static final int GS2LS_ASK_VERIFY_SESSION = 20003;
    }
}