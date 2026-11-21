package com.gzc.just.play.last.war.loginserver.service;

/**
 * 用户信息类
 */
public class UserInfo {
    private final Long userId;

    private final String username;

    private final String password;

    private final String email;

    private final long createTime;

    /** 最近登录时间：登录请求线程写、会话校验线程读，属跨线程发布，保留 volatile。 */
    private volatile long lastLoginTime;

    /** 登录次数：登录请求线程自增、其它线程读，属跨线程发布，保留 volatile。 */
    private volatile int loginCount;

    public UserInfo(Long userId, String username, String password, String email) {
        this.userId = userId;
        this.username = username;
        this.password = password;
        this.email = email;
        this.createTime = System.currentTimeMillis();
        this.lastLoginTime = 0;
        this.loginCount = 0;
    }

    // Getter 方法
    public Long getUserId() {
        return userId;
    }

    public String getUsername() {
        return username;
    }

    public String getPassword() {
        return password;
    }

    public String getEmail() {
        return email;
    }

    public long getCreateTime() {
        return createTime;
    }

    public long getLastLoginTime() {
        return lastLoginTime;
    }

    public int getLoginCount() {
        return loginCount;
    }

    // Setter 方法
    public void setLastLoginTime(long lastLoginTime) {
        this.lastLoginTime = lastLoginTime;
    }

    public void incrementLoginCount() {
        this.loginCount++;
    }
}
