package com.gzc.just.play.last.war.gate.session;

import io.netty.channel.Channel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 会话管理器
 * 管理客户端会话和服务器连接
 */
@Slf4j
@Component
public class SessionManager {
    // 会话ID生成器
    private final AtomicInteger sessionIdGenerator = new AtomicInteger(1);
    
    // 客户端会话映射: sessionId -> ClientSession
    private final Map<Integer, ClientSession> clientSessions = new ConcurrentHashMap<>();
    
    // 用户名到会话ID的映射: username -> sessionId
    private final Map<String, Integer> usernameToSessionId = new ConcurrentHashMap<>();
    
    // 通道到会话ID的映射: Channel -> sessionId
    private final Map<Channel, Integer> channelToSessionId = new ConcurrentHashMap<>();
    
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
}