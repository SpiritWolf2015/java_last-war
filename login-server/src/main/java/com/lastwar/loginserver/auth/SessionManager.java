package com.lastwar.loginserver.auth;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 会话管理器
 */
@Component
@Slf4j
public class SessionManager {
    
    // 会话存储（实际项目中应该使用Redis等分布式存储）
    private final Map<String, Session> sessions = new ConcurrentHashMap<>();
    
    // 用户ID到会话的映射
    private final Map<Long, String> userIdToSessionId = new ConcurrentHashMap<>();
    
    // 会话超时时间（秒）
    @Value("${session.timeout:1800}")
    private long sessionTimeout;
    
    // 会话清理间隔（秒）
    @Value("${session.cleanup.interval:60}")
    private int cleanupInterval;
    
    /**
     * 创建会话
     */
    public Session createSession(long userId, String username, String clientIp) {
        String sessionId = generateSessionId(userId);
        
        Session session = new Session();
        session.setSessionId(sessionId);
        session.setUserId(userId);
        session.setUsername(username);
        session.setClientIp(clientIp);
        session.setCreateTime(Instant.now());
        session.setLastAccessTime(Instant.now());
        session.setExpireTime(Instant.now().plusSeconds(sessionTimeout));
        
        sessions.put(sessionId, session);
        userIdToSessionId.put(userId, sessionId);
        
        log.info("Session created for user: {}", username);
        return session;
    }
    
    /**
     * 获取会话
     */
    public Session getSession(String sessionId) {
        Session session = sessions.get(sessionId);
        if (session == null) {
            return null;
        }
        
        // 检查会话是否过期
        if (Instant.now().isAfter(session.getExpireTime())) {
            removeSession(sessionId);
            return null;
        }
        
        // 更新最后访问时间
        session.setLastAccessTime(Instant.now());
        
        return session;
    }
    
    /**
     * 获取用户会话
     */
    public Session getSessionByUserId(long userId) {
        String sessionId = userIdToSessionId.get(userId);
        if (sessionId == null) {
            return null;
        }
        
        return getSession(sessionId);
    }
    
    /**
     * 移除会话
     */
    public void removeSession(String sessionId) {
        Session session = sessions.remove(sessionId);
        if (session != null) {
            userIdToSessionId.remove(session.getUserId());
            log.info("Session removed for user: {}", session.getUsername());
        }
    }
    
    /**
     * 移除用户会话
     */
    public void removeSessionByUserId(long userId) {
        String sessionId = userIdToSessionId.get(userId);
        if (sessionId != null) {
            removeSession(sessionId);
        }
    }
    
    /**
     * 更新会话过期时间
     */
    public void refreshSession(String sessionId) {
        Session session = sessions.get(sessionId);
        if (session != null) {
            session.setLastAccessTime(Instant.now());
            session.setExpireTime(Instant.now().plusSeconds(sessionTimeout));
        }
    }
    
    /**
     * 获取会话数量
     */
    public int getSessionCount() {
        return sessions.size();
    }
    
    /**
     * 定时清理过期会话
     */
    @Scheduled(fixedDelayString = "#{${session.cleanup.interval:60} * 1000}")
    public void cleanupExpiredSessions() {
        int count = 0;
        Instant now = Instant.now();
        
        for (Map.Entry<String, Session> entry : sessions.entrySet()) {
            Session session = entry.getValue();
            if (now.isAfter(session.getExpireTime())) {
                sessions.remove(entry.getKey());
                userIdToSessionId.remove(session.getUserId());
                count++;
            }
        }
        
        if (count > 0) {
            log.info("Cleaned up {} expired sessions", count);
        }
    }
    
    /**
     * 生成会话ID
     */
    private String generateSessionId(long userId) {
        return "LS_" + userId + "_" + System.currentTimeMillis();
    }
    
    /**
     * 会话信息
     */
    public static class Session {
        private String sessionId;
        private Long userId;
        private String username;
        private String clientIp;
        private Instant createTime;
        private Instant lastAccessTime;
        private Instant expireTime;
        
        // Getters and Setters
        public String getSessionId() {
            return sessionId;
        }
        
        public void setSessionId(String sessionId) {
            this.sessionId = sessionId;
        }
        
        public Long getUserId() {
            return userId;
        }
        
        public void setUserId(Long userId) {
            this.userId = userId;
        }
        
        public String getUsername() {
            return username;
        }
        
        public void setUsername(String username) {
            this.username = username;
        }
        
        public String getClientIp() {
            return clientIp;
        }
        
        public void setClientIp(String clientIp) {
            this.clientIp = clientIp;
        }
        
        public Instant getCreateTime() {
            return createTime;
        }
        
        public void setCreateTime(Instant createTime) {
            this.createTime = createTime;
        }
        
        public Instant getLastAccessTime() {
            return lastAccessTime;
        }
        
        public void setLastAccessTime(Instant lastAccessTime) {
            this.lastAccessTime = lastAccessTime;
        }
        
        public Instant getExpireTime() {
            return expireTime;
        }
        
        public void setExpireTime(Instant expireTime) {
            this.expireTime = expireTime;
        }
    }
}