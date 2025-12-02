package com.gzc.just.play.last.war.allinone.robot;

/**
 * 简化的机器人管理器配置类
 * 临时解决方案，避免包依赖问题
 */
public class SimpleRobotManagerConfig {
    
    /**
     * 最大并发机器人数
     */
    private int maxConcurrentRobots = 50;
    
    /**
     * 初始机器人ID
     */
    private int initialRobotId = 10000;
    
    /**
     * 心跳间隔(毫秒)
     */
    private long heartbeatInterval = 1000;
    
    /**
     * 重连间隔(毫秒)
     */
    private long reconnectInterval = 5000;
    
    /**
     * 登录服务器地址
     */
    private String loginServerHost = "localhost";
    
    /**
     * 登录服务器端口
     */
    private int loginServerPort = 10001;
    
    // Getters and Setters
    public int getMaxConcurrentRobots() {
        return maxConcurrentRobots;
    }
    
    public void setMaxConcurrentRobots(int maxConcurrentRobots) {
        this.maxConcurrentRobots = maxConcurrentRobots;
    }
    
    public int getInitialRobotId() {
        return initialRobotId;
    }
    
    public void setInitialRobotId(int initialRobotId) {
        this.initialRobotId = initialRobotId;
    }
    
    public long getHeartbeatInterval() {
        return heartbeatInterval;
    }
    
    public void setHeartbeatInterval(long heartbeatInterval) {
        this.heartbeatInterval = heartbeatInterval;
    }
    
    public long getReconnectInterval() {
        return reconnectInterval;
    }
    
    public void setReconnectInterval(long reconnectInterval) {
        this.reconnectInterval = reconnectInterval;
    }
    
    public String getLoginServerHost() {
        return loginServerHost;
    }
    
    public void setLoginServerHost(String loginServerHost) {
        this.loginServerHost = loginServerHost;
    }
    
    public int getLoginServerPort() {
        return loginServerPort;
    }
    
    public void setLoginServerPort(int loginServerPort) {
        this.loginServerPort = loginServerPort;
    }
    
    @Override
    public String toString() {
        return "SimpleRobotManagerConfig{" +
                "maxConcurrentRobots=" + maxConcurrentRobots +
                ", initialRobotId=" + initialRobotId +
                ", heartbeatInterval=" + heartbeatInterval +
                ", reconnectInterval=" + reconnectInterval +
                ", loginServerHost='" + loginServerHost + '\'' +
                ", loginServerPort=" + loginServerPort +
                '}';
    }
}