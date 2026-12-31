package com.gzc.just.play.last.war.robotclient;

import javax.inject.Inject;
import javax.inject.Singleton;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;

/**
 * 机器人客户端属性配置
 * 基于C++配置实现
 */
@Singleton
public class RobotClientProperties implements ProcessService {
    private final RobotServerConfigFactoryDao robotServerConfigFactoryDao;

    /** 由图构造的默认实例。 */
    @Inject
    public RobotClientProperties(RobotServerConfigFactoryDao robotServerConfigFactoryDao) {
        this.robotServerConfigFactoryDao = robotServerConfigFactoryDao;
        this.loginServer = robotServerConfigFactoryDao.create("127.0.0.1", 31001);
        this.gateServer = robotServerConfigFactoryDao.create("127.0.0.1", 40001);
    }

    /**
     * 是否启用机器人客户端
     */
    private boolean enabled = false;

    /**
     * 最大并发机器人数量
     */
    private int maxRobots = 50;

    /**
     * 初始机器人数量
     */
    private int initialCount = 0;

    /**
     * 初始机器人ID起始值
     */
    private long initialRobotId = 10000;

    /**
     * 等待依赖服务在 Nacos 中变为 tcpReady 的超时时间（毫秒）
     */
    private long serviceWaitTimeoutMs = 60000;

    /**
     * 心跳间隔（毫秒）
     */
    private long heartbeatInterval = 10000;

    /**
     * 重连间隔（毫秒）
     */
    private long reconnectInterval = 5000;

    /**
     * 默认登录服务器配置
     */
    private ServerConfig loginServer;

    /**
     * 默认网关服务器配置
     */
    private ServerConfig gateServer;

    /**
     * 机器人默认配置
     */
    private RobotDefaultConfig robotDefault = new RobotDefaultConfig();

    // Getter 与 Setter
    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public int getMaxRobots() {
        return maxRobots;
    }

    public void setMaxRobots(int maxRobots) {
        this.maxRobots = maxRobots;
    }

    public int getInitialCount() {
        return initialCount;
    }

    public void setInitialCount(int initialCount) {
        this.initialCount = initialCount;
    }

    public long getInitialRobotId() {
        return initialRobotId;
    }

    public void setInitialRobotId(long initialRobotId) {
        this.initialRobotId = initialRobotId;
    }

    public long getServiceWaitTimeoutMs() {
        return serviceWaitTimeoutMs;
    }

    public void setServiceWaitTimeoutMs(long serviceWaitTimeoutMs) {
        this.serviceWaitTimeoutMs = serviceWaitTimeoutMs;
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

    public ServerConfig getLoginServer() {
        return loginServer;
    }

    public void setLoginServer(ServerConfig loginServer) {
        this.loginServer = loginServer;
    }

    public ServerConfig getGateServer() {
        return gateServer;
    }

    public void setGateServer(ServerConfig gateServer) {
        this.gateServer = gateServer;
    }

    public RobotDefaultConfig getRobotDefault() {
        return robotDefault;
    }

    public void setRobotDefault(RobotDefaultConfig robotDefault) {
        this.robotDefault = robotDefault;
    }
}
