package com.gzc.just.play.last.war.testclient.robot;

/**
 * 机器人管理器配置
 */
public class RobotManagerConfig {
    
    /**
     * 最大并发机器人数
     */
    private int maxConcurrentRobots = 100;
    
    /**
     * 初始机器人ID
     */
    private int initialRobotId = 10000;
    
    /**
     * 登录服务器地址
     */
    private String loginServerHost = "localhost";
    
    /**
     * 登录服务器端口
     */
    private int loginServerPort = 10001;
    
    /**
     * 平台ID
     */
    private int platformId = 1;
    
    /**
     * 心跳间隔(毫秒)
     */
    private long heartbeatInterval = 30000;
    
    /**
     * 连接超时时间(毫秒)
     */
    private long connectionTimeout = 60000;
    
    public RobotManagerConfig() {
    }
    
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
    
    public int getPlatformId() {
        return platformId;
    }
    
    public void setPlatformId(int platformId) {
        this.platformId = platformId;
    }
    
    public long getHeartbeatInterval() {
        return heartbeatInterval;
    }
    
    public void setHeartbeatInterval(long heartbeatInterval) {
        this.heartbeatInterval = heartbeatInterval;
    }
    
    public long getConnectionTimeout() {
        return connectionTimeout;
    }
    
    public void setConnectionTimeout(long connectionTimeout) {
        this.connectionTimeout = connectionTimeout;
    }
    
    @Override
    public String toString() {
        return "RobotManagerConfig{" +
                "maxConcurrentRobots=" + maxConcurrentRobots +
                ", initialRobotId=" + initialRobotId +
                ", loginServerHost='" + loginServerHost + '\'' +
                ", loginServerPort=" + loginServerPort +
                ", platformId=" + platformId +
                '}';
    }
}
