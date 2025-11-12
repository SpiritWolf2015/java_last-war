package com.lastwar.gateserver.login;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gzc.just.play.last.war.common.message.Message;
import com.gzc.just.play.last.war.gate.session.SessionManager;
import com.lastwar.gateserver.login.LoginMessage;
import org.springframework.beans.factory.annotation.Autowired;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;
import io.netty.handler.codec.LengthFieldPrepender;
import io.netty.handler.timeout.IdleState;
import io.netty.handler.timeout.IdleStateEvent;
import io.netty.handler.timeout.IdleStateHandler;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.time.Instant;
import java.util.concurrent.TimeUnit;

/**
 * LoginServer连接管理器
 */
@Component
public class LoginServerManager {
    private static final Logger log = LoggerFactory.getLogger(LoginServerManager.class);
    
    @Value("${login.server.host:127.0.0.1}")
    private String loginServerHost;
    
    @Value("${login.server.port:30001}")
    private int loginServerPort;
    
    @Value("${gate.server.id:1}")
    private int gateServerId;
    
    @Value("${gate.server.password:test_password}")
    private String gateServerPassword;
    
    @Value("${gate.server.port:40001}")
    private int gateServerPort;
    
    private EventLoopGroup workerGroup;
    private Channel loginServerChannel;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private boolean registered = false;
    
    @Autowired
    private SessionManager sessionManager;
    
    private static final int MAX_RECONNECT_ATTEMPTS = 5;
    private int reconnectAttempts = 0;
    
    @PostConstruct
    public void connect() {
        workerGroup = new NioEventLoopGroup();
        connectToLoginServer();
    }
    
    @PreDestroy
    public void disconnect() {
        if (loginServerChannel != null) {
            loginServerChannel.close();
        }
        workerGroup.shutdownGracefully();
    }
    
    /**
     * 连接到LoginServer
     */
    public void connectToLoginServer() {
        try {
            Bootstrap bootstrap = new Bootstrap();
            bootstrap.group(workerGroup)
                    .channel(NioSocketChannel.class)
                    .option(ChannelOption.SO_KEEPALIVE, true)
                    .handler(new ChannelInitializer<SocketChannel>() {
                        @Override
                        protected void initChannel(SocketChannel ch) throws Exception {
                            ch.pipeline()
                                    // 添加空闲状态处理器
                                    .addLast(new IdleStateHandler(0, 30, 0))
                                    // 添加长度字段解码器
                                    .addLast(new LengthFieldBasedFrameDecoder(65536, 0, 4, 0, 4))
                                    // 添加长度字段编码器
                                    .addLast(new LengthFieldPrepender(4))
                                    // 添加消息处理器
                                    .addLast(new LoginServerClientHandler());
                        }
                    });
            
            // 连接到LoginServer
            ChannelFuture future = bootstrap.connect(loginServerHost, loginServerPort).sync();
            loginServerChannel = future.channel();
            
            log.info("Connected to LoginServer at {}:{}", loginServerHost, loginServerPort);
            
            // 重置重连尝试次数
            reconnectAttempts = 0;
            
            // 注册GateServer
            registerGateServer();
        } catch (Exception e) {
            log.error("Failed to connect to LoginServer", e);
            scheduleReconnect();
        }
    }
    
    /**
     * 注册GateServer到LoginServer
     */
    private void registerGateServer() {
        try {
            GS2LSAskRegister registerRequest = new GS2LSAskRegister();
            registerRequest.setGateServerId(gateServerId);
            registerRequest.setGateServerIp("127.0.0.1");
            registerRequest.setGateServerPort(gateServerPort);
            registerRequest.setPassword(gateServerPassword);
            registerRequest.setMaxConnections(1000);
            registerRequest.setCurrentConnections(0);
            registerRequest.setTimestamp(System.currentTimeMillis());
            
            // 发送注册请求
            sendMessage(registerRequest, GS2LSMessageId.GS2LS_ASK_REGISTER);
            
            log.info("Sent registration request to LoginServer");
        } catch (Exception e) {
            log.error("Failed to register with LoginServer", e);
        }
    }
    
    /**
     * 发送消息到LoginServer
     */
    public void sendMessage(LoginMessage message, int messageId) {
        if (loginServerChannel != null && loginServerChannel.isActive()) {
            try {
                message.setMessageId(messageId);
                message.setTimestamp(System.currentTimeMillis());
                
                String json = objectMapper.writeValueAsString(message);
                
                Message msg = new Message();
                msg.setMessageId(messageId);
                msg.setSequence(0);
                msg.setTimestamp(System.currentTimeMillis());
                msg.setBody(json);
                
                loginServerChannel.writeAndFlush(msg);
            } catch (Exception e) {
                log.error("Failed to send message to LoginServer", e);
            }
        } else {
            log.warn("LoginServer connection is not active, cannot send message");
        }
    }
    
    /**
     * 处理LoginServer响应
     */
    public void handleLoginServerResponse(Message message) {
        switch (message.getMessageId()) {
            case LS2GSMessageId.LS2GS_ASK_REGISTER_RET:
                handleRegisterResponse(message);
                break;
            case LS2GSMessageId.LS2GS_ASK_LOGIN_RET:
                handleLoginResponse(message);
                break;
            case LS2GSMessageId.LS2GS_ASK_VERIFY_SESSION_RET:
                handleVerifySessionResponse(message);
                break;
            case LS2GSMessageId.LS2GS_ASK_PING_RET:
                handlePingResponse(message);
                break;
            default:
                log.warn("Unknown message ID from LoginServer: {}", message.getMessageId());
                break;
        }
    }
    
    /**
     * 处理注册响应
     */
    private void handleRegisterResponse(Message message) {
        try {
            LS2GSAskRegisterRet response = objectMapper.readValue(message.getBody(), LS2GSAskRegisterRet.class);
            
            if (response.getResult() == 0) {
                registered = true;
                log.info("Successfully registered with LoginServer");
            } else {
                log.error("Failed to register with LoginServer: {}", response.getErrorMessage());
            }
        } catch (Exception e) {
            log.error("Failed to handle register response", e);
        }
    }
    
    /**
     * 处理登录响应
     */
    private void handleLoginResponse(Message message) {
        try {
            LS2GSAskLoginRet response = objectMapper.readValue(message.getBody(), LS2GSAskLoginRet.class);
            
            // 委托给SessionManager处理登录响应
            sessionManager.handleLoginResponse(response);
            
            log.info("Received login response for user {}: {}", response.getUserId(), response.getResult());
        } catch (Exception e) {
            log.error("Failed to handle login response", e);
        }
    }
    
    /**
     * 处理会话验证响应
     */
    private void handleVerifySessionResponse(Message message) {
        try {
            LS2GSAskVerifySessionRet response = objectMapper.readValue(message.getBody(), LS2GSAskVerifySessionRet.class);
            
            // 这里应该将会话验证响应转发给客户端
            // 具体实现取决于GateServer的客户端管理方式
            
            log.info("Received verify session response for user {}: {}", response.getUserId(), response.getResult());
        } catch (Exception e) {
            log.error("Failed to handle verify session response", e);
        }
    }
    
    /**
     * 处理心跳响应
     */
    private void handlePingResponse(Message message) {
        log.debug("Received ping response from LoginServer");
    }
    
    /**
     * 发送心跳
     */
    @Scheduled(fixedDelay = 30000) // 每30秒发送一次心跳
    public void sendHeartbeat() {
        if (registered && loginServerChannel != null && loginServerChannel.isActive()) {
            try {
                LoginMessage pingMessage = new LoginMessage() {};
                sendMessage(pingMessage, GS2LSMessageId.GS2LS_ASK_PING);
            } catch (Exception e) {
                log.error("Failed to send heartbeat to LoginServer", e);
            }
        }
    }
    
    /**
     * 安排重连
     */
    private void scheduleReconnect() {
        if (reconnectAttempts < MAX_RECONNECT_ATTEMPTS) {
            reconnectAttempts++;
            long delay = Math.min(5000 * reconnectAttempts, 30000); // 最多等待30秒
            
            log.info("Scheduling reconnect attempt {} in {} ms", reconnectAttempts, delay);
            
            try {
                Thread.sleep(delay);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            
            connectToLoginServer();
        } else {
            log.error("Maximum reconnection attempts ({}) reached, giving up", MAX_RECONNECT_ATTEMPTS);
        }
    }
    
    /**
     * LoginServer连接状态
     */
    public boolean isConnected() {
        return loginServerChannel != null && loginServerChannel.isActive() && registered;
    }
    
    /**
     * LoginServer客户端处理器
     */
    private class LoginServerClientHandler extends SimpleChannelInboundHandler<Message> {
        @Override
        protected void channelRead0(ChannelHandlerContext ctx, Message msg) throws Exception {
            handleLoginServerResponse(msg);
        }
        
        @Override
        public void channelActive(ChannelHandlerContext ctx) throws Exception {
            log.info("Connected to LoginServer: {}", ctx.channel().remoteAddress());
            super.channelActive(ctx);
        }
        
        @Override
        public void channelInactive(ChannelHandlerContext ctx) throws Exception {
            log.warn("Disconnected from LoginServer: {}", ctx.channel().remoteAddress());
            registered = false;
            scheduleReconnect();
            super.channelInactive(ctx);
        }
        
        @Override
        public void userEventTriggered(ChannelHandlerContext ctx, Object evt) throws Exception {
            if (evt instanceof IdleStateEvent) {
                IdleStateEvent event = (IdleStateEvent) evt;
                if (event.state() == IdleState.WRITER_IDLE) {
                    // 发送心跳
                    LoginMessage pingMessage = new LoginMessage() {};
                    sendMessage(pingMessage, GS2LSMessageId.GS2LS_ASK_PING);
                }
            } else {
                super.userEventTriggered(ctx, evt);
            }
        }
        
        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
            log.error("Exception in LoginServer connection", cause);
            ctx.close();
        }
    }
    
    // 消息ID常量
    public static class GS2LSMessageId {
        public static final int GS2LS_ASK_REGISTER = 20005;
        public static final int GS2LS_ASK_PING = 20004;
        public static final int GS2LS_ASK_LOGIN = 20001;
        public static final int GS2LS_ASK_VERIFY_SESSION = 20003;
    }
    
    public static class LS2GSMessageId {
        public static final int LS2GS_ASK_REGISTER_RET = 10005;
        public static final int LS2GS_ASK_PING_RET = 10004;
        public static final int LS2GS_ASK_LOGIN_RET = 10001;
        public static final int LS2GS_ASK_VERIFY_SESSION_RET = 10003;
    }
    
    // 消息类定义
    @EqualsAndHashCode(callSuper=false)
    public static class GS2LSAskRegister extends LoginMessage {
        private int gateServerId;
        private String gateServerIp;
        private int gateServerPort;
        private String password;
        private int maxConnections;
        private int currentConnections;
        private long timestamp;
        private String extData; // 重命名为extData以避免与父类可能的冲突
        
        // Getter和Setter方法
        public int getGateServerId() {
            return gateServerId;
        }
        
        public void setGateServerId(int gateServerId) {
            this.gateServerId = gateServerId;
        }
        
        public String getGateServerIp() {
            return gateServerIp;
        }
        
        public void setGateServerIp(String gateServerIp) {
            this.gateServerIp = gateServerIp;
        }
        
        public int getGateServerPort() {
            return gateServerPort;
        }
        
        public void setGateServerPort(int gateServerPort) {
            this.gateServerPort = gateServerPort;
        }
        
        public String getPassword() {
            return password;
        }
        
        public void setPassword(String password) {
            this.password = password;
        }
        
        public int getMaxConnections() {
            return maxConnections;
        }
        
        public void setMaxConnections(int maxConnections) {
            this.maxConnections = maxConnections;
        }
        
        public int getCurrentConnections() {
            return currentConnections;
        }
        
        public void setCurrentConnections(int currentConnections) {
            this.currentConnections = currentConnections;
        }
        
        public long getTimestamp() {
            return timestamp;
        }
        
        public void setTimestamp(long timestamp) {
            this.timestamp = timestamp;
        }
        
        public String getExtData() {
            return extData;
        }
        
        public void setExtData(String extData) {
            this.extData = extData;
        }
    }
    
    @EqualsAndHashCode(callSuper=false)
    public static class GS2LSAskLogin extends LoginMessage {
        private String username;
        private String password;
        private String clientVersion;
        private String deviceId;
        private int serverId;
        private String clientIp;
        private long timestamp;
        private String extData; // 重命名为extData以避免与父类可能的冲突
        
        // Getter和Setter方法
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
        
        public String getClientIp() {
            return clientIp;
        }
        
        public void setClientIp(String clientIp) {
            this.clientIp = clientIp;
        }
        
        public long getTimestamp() {
            return timestamp;
        }
        
        public void setTimestamp(long timestamp) {
            this.timestamp = timestamp;
        }
        
        public String getExtData() {
            return extData;
        }
        
        public void setExtData(String extData) {
            this.extData = extData;
        }
    }
    
    @EqualsAndHashCode(callSuper=false)
    public static class LS2GSAskRegisterRet extends LoginMessage {
        private int result;
        private int loginServerId;
        private String loginServerIp;
        private int loginServerPort;
        private int heartbeatInterval;
        private String errorMessage;
        private long timestamp;
        private String extData; // 重命名为extData以避免与父类可能的冲突
        
        // Getter和Setter方法
        public int getResult() {
            return result;
        }
        
        public void setResult(int result) {
            this.result = result;
        }
        
        public int getLoginServerId() {
            return loginServerId;
        }
        
        public void setLoginServerId(int loginServerId) {
            this.loginServerId = loginServerId;
        }
        
        public String getLoginServerIp() {
            return loginServerIp;
        }
        
        public void setLoginServerIp(String loginServerIp) {
            this.loginServerIp = loginServerIp;
        }
        
        public int getLoginServerPort() {
            return loginServerPort;
        }
        
        public void setLoginServerPort(int loginServerPort) {
            this.loginServerPort = loginServerPort;
        }
        
        public int getHeartbeatInterval() {
            return heartbeatInterval;
        }
        
        public void setHeartbeatInterval(int heartbeatInterval) {
            this.heartbeatInterval = heartbeatInterval;
        }
        
        public String getErrorMessage() {
            return errorMessage;
        }
        
        public void setErrorMessage(String errorMessage) {
            this.errorMessage = errorMessage;
        }
        
        public long getTimestamp() {
            return timestamp;
        }
        
        public void setTimestamp(long timestamp) {
            this.timestamp = timestamp;
        }
        
        public String getExtData() {
            return extData;
        }
        
        public void setExtData(String extData) {
            this.extData = extData;
        }
    }
    
    @EqualsAndHashCode(callSuper=false)
    public static class LS2GSAskLoginRet extends LoginMessage {
        private int result;
        private long userId;
        private String token;
        private long tokenExpire;
        private String nickname;
        private int level;
        private String errorMessage;
        private String serverInfo;
        private long timestamp;
        private String extData; // 重命名为extData以避免与父类可能的冲突
        
        // Getter和Setter方法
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
        
        public long getTimestamp() {
            return timestamp;
        }
        
        public void setTimestamp(long timestamp) {
            this.timestamp = timestamp;
        }
        
        public String getExtData() {
            return extData;
        }
        
        public void setExtData(String extData) {
            this.extData = extData;
        }
    }
    
    @EqualsAndHashCode(callSuper=false)
    public static class LS2GSAskVerifySessionRet extends LoginMessage {
        private int result;
        private long userId;
        private String nickname;
        private int level;
        private long tokenRemainingTime;
        private String errorMessage;
        private long timestamp;
        private String extData; // 重命名为extData以避免与父类可能的冲突
        
        // Getter和Setter方法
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
        
        public long getTokenRemainingTime() {
            return tokenRemainingTime;
        }
        
        public void setTokenRemainingTime(long tokenRemainingTime) {
            this.tokenRemainingTime = tokenRemainingTime;
        }
        
        public String getErrorMessage() {
            return errorMessage;
        }
        
        public void setErrorMessage(String errorMessage) {
            this.errorMessage = errorMessage;
        }
        
        public long getTimestamp() {
            return timestamp;
        }
        
        public void setTimestamp(long timestamp) {
            this.timestamp = timestamp;
        }
        
        public String getExtData() {
            return extData;
        }
        
        public void setExtData(String extData) {
            this.extData = extData;
        }
    }
}