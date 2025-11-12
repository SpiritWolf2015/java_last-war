package com.gzc.just.play.last.war.gate.session;

import io.netty.channel.Channel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.atomic.AtomicLong;

/**
 * 客户端会话
 */
public class ClientSession {
    private static final Logger log = LoggerFactory.getLogger(ClientSession.class);
    // 会话ID
    private final int sessionId;
    
    // Netty通道
    private final Channel channel;
    
    // 用户名
    private String username;
    
    // 用户ID
    private long userId;
    
    // 用户令牌
    private String token;
    
    // 创建时间
    private final long createTime;
    
    // 最后活跃时间
    private volatile long lastActiveTime;
    
    // 是否已认证
    private volatile boolean authenticated;
    
    // 分配的场景服务器ID
    private int sceneServerId;
    
    // 消息计数器
    private final AtomicLong messageCount = new AtomicLong(0);
    
    // 断线重连次数
    private volatile int reconnectCount = 0;
    
    // Getter和Setter方法
    public int getSessionId() {
        return sessionId;
    }
    
    public Channel getChannel() {
        return channel;
    }
    
    public String getUsername() {
        return username;
    }
    
    public void setUsername(String username) {
        this.username = username;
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
    
    public long getCreateTime() {
        return createTime;
    }
    
    public long getLastActiveTime() {
        return lastActiveTime;
    }
    
    public void setLastActiveTime(long lastActiveTime) {
        this.lastActiveTime = lastActiveTime;
    }
    
    public boolean isAuthenticated() {
        return authenticated;
    }
    
    public void setAuthenticated(boolean authenticated) {
        this.authenticated = authenticated;
    }
    
    public int getSceneServerId() {
        return sceneServerId;
    }
    
    public void setSceneServerId(int sceneServerId) {
        this.sceneServerId = sceneServerId;
    }
    
    public long getMessageCount() {
        return messageCount.get();
    }
    
    public int getReconnectCount() {
        return reconnectCount;
    }
    
    public void setReconnectCount(int reconnectCount) {
        this.reconnectCount = reconnectCount;
    }
    
    public ClientSession(int sessionId, Channel channel) {
        this.sessionId = sessionId;
        this.channel = channel;
        this.createTime = System.currentTimeMillis();
        this.lastActiveTime = this.createTime;
        this.authenticated = false;
    }
    
    /**
     * 更新活跃时间
     */
    public void updateActiveTime() {
        this.lastActiveTime = System.currentTimeMillis();
    }
    
    /**
     * 增加消息计数
     */
    public long incrementMessageCount() {
        return messageCount.incrementAndGet();
    }
    
    /**
     * 检查会话是否活跃
     */
    public boolean isActive() {
        return channel != null && channel.isActive();
    }
    
    /**
     * 检查会话是否超时
     */
    public boolean isTimeout(long timeoutMs) {
        return System.currentTimeMillis() - lastActiveTime > timeoutMs;
    }
    
    /**
     * 关闭会话
     */
    public void close() {
        if (channel != null && channel.isActive()) {
            channel.close();
        }
        log.info("Client session closed: sessionId={}, username={}", sessionId, username);
    }
    
    /**
     * 发送消息
     */
    public void sendMessage(Object message) {
        if (isActive()) {
            channel.writeAndFlush(message);
            incrementMessageCount();
            updateActiveTime();
        }
    }
}