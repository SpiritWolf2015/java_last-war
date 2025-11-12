package com.gzc.just.play.last.war.gate.session;

import io.netty.channel.Channel;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;

import java.util.concurrent.atomic.AtomicLong;

/**
 * 客户端会话
 */
@Data
@Slf4j
public class ClientSession {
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
    
    @Override
    public String toString() {
        return "ClientSession{" +
                "sessionId=" + sessionId +
                ", username='" + username + '\'' +
                ", userId=" + userId +
                ", authenticated=" + authenticated +
                ", sceneServerId=" + sceneServerId +
                ", messageCount=" + messageCount.get() +
                ", reconnectCount=" + reconnectCount +
                '}';
    }
}