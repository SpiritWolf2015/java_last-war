package com.gzc.just.play.last.war.loginserver.service;

import java.util.UUID;

/**
 * 登录会话类
 */
public class LoginSession {
    private final Long userId;

    private final String username;

    private final String token;

    private final long loginTime;

    /** 最近活跃时间：请求线程写、会话清理/校验线程读，属跨线程发布，保留 volatile。 */
    private volatile long lastActiveTime;

    private final String sessionId;

    public LoginSession(Long userId, String username, String token) {
        this.userId = userId;
        this.username = username;
        this.token = token;
        this.loginTime = System.currentTimeMillis();
        this.lastActiveTime = this.loginTime;
        this.sessionId = UUID.randomUUID().toString();
    }

    // Getter 方法
    public Long getUserId() {
        return userId;
    }

    public String getUsername() {
        return username;
    }

    public String getToken() {
        return token;
    }

    public long getLoginTime() {
        return loginTime;
    }

    public long getLastActiveTime() {
        return lastActiveTime;
    }

    public String getSessionId() {
        return sessionId;
    }

    // Setter 方法
    public void setLastActiveTime(long lastActiveTime) {
        this.lastActiveTime = lastActiveTime;
    }
}
