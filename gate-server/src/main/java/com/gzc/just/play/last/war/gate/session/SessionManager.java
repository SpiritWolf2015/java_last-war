package com.gzc.just.play.last.war.gate.session;

import com.lastwar.gateserver.login.LoginHandler;
import io.netty.channel.Channel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 会话管理器
 * 管理客户端会话和服务器连接
 */
@Component
public class SessionManager {
    private static final Logger log = LoggerFactory.getLogger(SessionManager.class);
    // 会话ID生成器
    private final AtomicInteger sessionIdGenerator = new AtomicInteger(1);
    
    // 客户端会话映射: sessionId -> ClientSession
    private final Map<Integer, ClientSession> clientSessions = new ConcurrentHashMap<>();
    
    // 用户名到会话ID的映射: username -> sessionId
    private final Map<String, Integer> usernameToSessionId = new ConcurrentHashMap<>();
    
    // 通道到会话ID的映射: Channel -> sessionId
    private final Map<Channel, Integer> channelToSessionId = new ConcurrentHashMap<>();
    
    // 待登录会话映射: username -> ClientSession
    private final Map<String, ClientSession> pendingLoginSessions = new ConcurrentHashMap<>();
    
    /**
     * 创建客户端会话
     */
    public ClientSession createClientSession(Channel channel) {
        int sessionId = sessionIdGenerator.getAndIncrement();
        ClientSession session = new ClientSession(sessionId, channel);
        
        clientSessions.put(sessionId, session);
        channelToSessionId.put(channel, sessionId);
        
        log.info("Created client session: sessionId={}", sessionId);
        return session;
    }
    
    /**
     * 获取客户端会话
     */
    public ClientSession getClientSession(int sessionId) {
        return clientSessions.get(sessionId);
    }
    
    /**
     * 根据用户名获取客户端会话
     */
    public ClientSession getClientSessionByUsername(String username) {
        Integer sessionId = usernameToSessionId.get(username);
        if (sessionId != null) {
            return clientSessions.get(sessionId);
        }
        return null;
    }
    
    /**
     * 根据通道获取客户端会话
     */
    public ClientSession getClientSessionByChannel(Channel channel) {
        Integer sessionId = channelToSessionId.get(channel);
        if (sessionId != null) {
            return clientSessions.get(sessionId);
        }
        return null;
    }
    
    /**
     * 更新用户认证信息
     */
    public void updateAuthentication(int sessionId, String username, long userId, String token) {
        ClientSession session = clientSessions.get(sessionId);
        if (session != null) {
            session.setUsername(username);
            session.setUserId(userId);
            session.setToken(token);
            session.setAuthenticated(true);
            
            usernameToSessionId.put(username, sessionId);
            
            log.info("Updated authentication: sessionId={}, username={}, userId={}", 
                    sessionId, username, userId);
        }
    }
    
    /**
     * 移除客户端会话
     */
    public void removeClientSession(int sessionId) {
        ClientSession session = clientSessions.remove(sessionId);
        if (session != null) {
            channelToSessionId.remove(session.getChannel());
            
            if (session.getUsername() != null) {
                usernameToSessionId.remove(session.getUsername());
            }
            
            log.info("Removed client session: sessionId={}", sessionId);
        }
    }
    
    /**
     * 移除通道关联的会话
     */
    public void removeSessionByChannel(Channel channel) {
        Integer sessionId = channelToSessionId.get(channel);
        if (sessionId != null) {
            removeClientSession(sessionId);
        }
    }
    
    /**
     * 清理超时会话
     */
    public void cleanupTimeoutSessions(long timeoutMs) {
        long currentTime = System.currentTimeMillis();
        for (Map.Entry<Integer, ClientSession> entry : clientSessions.entrySet()) {
            ClientSession session = entry.getValue();
            if (!session.isActive() || session.isTimeout(timeoutMs)) {
                log.info("Cleaning up timeout session: sessionId={}, username={}", 
                        session.getSessionId(), session.getUsername());
                removeClientSession(entry.getKey());
            }
        }
    }
    
    /**
     * 获取活跃会话数量
     */
    public int getActiveSessionCount() {
        int count = 0;
        for (ClientSession session : clientSessions.values()) {
            if (session.isActive()) {
                count++;
            }
        }
        return count;
    }
    
    /**
     * 获取已认证会话数量
     */
    public int getAuthenticatedSessionCount() {
        int count = 0;
        for (ClientSession session : clientSessions.values()) {
            if (session.isAuthenticated() && session.isActive()) {
                count++;
            }
        }
        return count;
    }
    
    /**
     * 获取所有客户端会话
     */
    public Map<Integer, ClientSession> getClientSessions() {
        return new java.util.HashMap<>(clientSessions);
    }
    
    /**
     * 添加待登录会话
     */
    public void addPendingLoginSession(String username, ClientSession clientSession) {
        pendingLoginSessions.put(username, clientSession);
        log.info("Added pending login session for user: {}", username);
    }
    
    /**
     * 获取待登录会话
     */
    public ClientSession getPendingLoginSession(String username) {
        return pendingLoginSessions.get(username);
    }
    
    /**
     * 移除待登录会话
     */
    public void removePendingLoginSession(String username) {
        pendingLoginSessions.remove(username);
        log.info("Removed pending login session for user: {}", username);
    }
    
    /**
     * 处理登录响应
     */
    public void handleLoginResponse(Object loginResponse) {
        try {
            // 使用反射获取响应对象的属性
            Class<?> responseClass = loginResponse.getClass();
            Field resultField = responseClass.getDeclaredField("result");
            Field userIdField = responseClass.getDeclaredField("userId");
            Field tokenField = responseClass.getDeclaredField("token");
            Field tokenExpireField = responseClass.getDeclaredField("tokenExpire");
            Field nicknameField = responseClass.getDeclaredField("nickname");
            Field levelField = responseClass.getDeclaredField("level");
            Field errorMessageField = responseClass.getDeclaredField("errorMessage");
            Field serverInfoField = responseClass.getDeclaredField("serverInfo");
            
            resultField.setAccessible(true);
            userIdField.setAccessible(true);
            tokenField.setAccessible(true);
            tokenExpireField.setAccessible(true);
            nicknameField.setAccessible(true);
            levelField.setAccessible(true);
            errorMessageField.setAccessible(true);
            serverInfoField.setAccessible(true);
            
            int result = (int) resultField.get(loginResponse);
            long userId = (long) userIdField.get(loginResponse);
            String token = (String) tokenField.get(loginResponse);
            long tokenExpire = (long) tokenExpireField.get(loginResponse);
            String nickname = (String) nicknameField.get(loginResponse);
            int level = (int) levelField.get(loginResponse);
            String errorMessage = (String) errorMessageField.get(loginResponse);
            String serverInfo = (String) serverInfoField.get(loginResponse);
            
            log.info("Processed login response for user: {}, result: {}", userId, result);
        } catch (Exception e) {
            log.error("Error handling login response", e);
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
}