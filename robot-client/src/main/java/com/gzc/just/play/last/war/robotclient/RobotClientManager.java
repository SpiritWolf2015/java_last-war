package com.gzc.just.play.last.war.robotclient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.common.scanner.MessageDeserializerScanner;
import com.gzc.just.play.last.war.common.scanner.MessageHandlerScanner;
import com.gzc.just.play.last.war.common.thread.VirtualExecutors;

/**
 * 机器人客户端管理器
 * 基于C++ RobotMgr类实现
 */
public class RobotClientManager implements ProcessService {
    private static final Logger LOGGER = LoggerFactory.getLogger(RobotClientManager.class);

    @Inject
    RobotClientProperties properties;

    @Inject
    MessageHandlerScanner messageHandlerScanner;

    @Inject
    MessageDeserializerScanner messageDeserializerScanner;

    @Inject
    NacosServiceWatcher nacosServiceWatcher;

    // 状态
    private final AtomicBoolean running = new AtomicBoolean(false);

    /** 启动时间：管理线程写、统计任务线程读，属跨线程发布，保留 volatile。 */
    private volatile long startTime = 0;

    // 机器人客户端列表
    private final Map<Long, RobotClient> robotClients = new ConcurrentHashMap<>();

    private final Map<Long, RobotClientConfig> robotConfigs = new ConcurrentHashMap<>();

    private final Map<Long, AtomicBoolean> reconnectingRobots = new ConcurrentHashMap<>();

    // 线程池（虚拟线程版，禁止创建传统平台线程池）
    private final ExecutorService executorService = VirtualExecutors.newVirtualPerTaskExecutor("robot-client");

    private final ScheduledExecutorService scheduledExecutor =
        VirtualExecutors.newVirtualScheduledExecutor("robot-client-scheduler");

    /**
     * 初始化
     */
    /** 显式注入进程级依赖，由装配入口调用。 */
    public void configure(RobotClientProperties properties, NacosServiceWatcher nacosServiceWatcher,
        MessageHandlerScanner messageHandlerScanner,
        MessageDeserializerScanner messageDeserializerScanner) {
        this.properties = properties;
        this.nacosServiceWatcher = nacosServiceWatcher;
        this.messageHandlerScanner = messageHandlerScanner;
        this.messageDeserializerScanner = messageDeserializerScanner;
    }

    public void initialize() {
        if (!properties.isEnabled()) {
            LOGGER.info("Robot client is disabled, skipping initialization");
            return;
        }

        LOGGER.info("Initializing robot client manager...");

        running.set(true);
        startTime = System.currentTimeMillis();

        // 初始化 Nacos 服务发现（强制）
        try {
            nacosServiceWatcher.start();
            LOGGER.info("Nacos service watcher started");

            // 等待 login-server 在 Nacos 中出现 tcpReady=true 的实例后再启动机器人连接
            nacosServiceWatcher.awaitTcpReady("login-server", properties.getServiceWaitTimeoutMs());

            // 更新服务器地址配置
            updateServerAddresses();
        } catch (Exception e) {
            throw new IllegalStateException(
                "Robot client requires Nacos tcpReady instances, but service discovery is not ready.", e);
        }

        // 启动心跳检查任务
        scheduledExecutor.scheduleAtFixedRate(new HeartbeatCheckTask(this), 30, 30, TimeUnit.SECONDS);

        // 启动统计报告任务
        scheduledExecutor.scheduleAtFixedRate(new StatisticsReportTask(this), 60, 60, TimeUnit.SECONDS);

        // 启动服务器地址更新任务
        scheduledExecutor.scheduleAtFixedRate(new ServerAddressUpdateTask(this), 0, 30, TimeUnit.SECONDS);

        LOGGER.info("Robot client manager initialized successfully");
    }

    /**
     * 创建机器人客户端
     */
    public RobotClient createRobot(RobotClientConfig config) {
        RobotClient robot = new RobotClient(
            config.getRobotId(),
            config.getUsername(),
            config.getPassword(),
            config.getNickname(),
            messageHandlerScanner,
            messageDeserializerScanner);

        RobotClientConfig runtimeConfig = prepareConfigForRobot(config);
        if (robot.connect(runtimeConfig)) {
            robotClients.put(config.getRobotId(), robot);
            robotConfigs.put(config.getRobotId(), runtimeConfig.copy());
            reconnectingRobots.remove(config.getRobotId());
            LOGGER.info("Robot {} created and connected", config.getRobotId());
        } else {
            LOGGER.error("Failed to create robot {}", config.getRobotId());
        }

        return robot;

    }

    /**
     * 创建多个机器人
     */
    public void createRobots(int count, RobotClientConfig templateConfig) {
        LOGGER.info("Creating {} robots with template: {}", count, templateConfig);

        for (int i = 0; i < count; i++) {
            long robotId = templateConfig.getRobotId() + i;

            RobotClientConfig config = new RobotClientConfig(
                robotId,
                templateConfig.getUsername() + "_" + robotId,
                templateConfig.getPassword(),
                templateConfig.getNickname() + "_" + robotId);

            // 复制其他配置
            config.setSex(templateConfig.getSex());
            config.setHeaderId(templateConfig.getHeaderId());
            config.setPlatformId(templateConfig.getPlatformId());
            config.setLoginServerHost(templateConfig.getLoginServerHost());
            config.setLoginServerPort(templateConfig.getLoginServerPort());
            config.setGateServerHost(templateConfig.getGateServerHost());
            config.setGateServerPort(templateConfig.getGateServerPort());
            config.setEnableAI(templateConfig.isEnableAI());
            config.setAiType(templateConfig.getAiType());

            createRobot(config);
        }

        LOGGER.info("{} robots created successfully", count);
    }

    private RobotClientConfig prepareConfigForRobot(RobotClientConfig sourceConfig) {
        RobotClientConfig configCopy = sourceConfig.copy();
        configCopy.setLoginServerHost(properties.getLoginServer().getHost());
        configCopy.setLoginServerPort(properties.getLoginServer().getPort());
        configCopy.setGateServerHost(properties.getGateServer().getHost());
        configCopy.setGateServerPort(properties.getGateServer().getPort());
        return configCopy;
    }

    /**
     * 断开机器人
     */
    public void disconnectRobot(long robotId) {
        RobotClient robot = robotClients.get(robotId);
        if (robot != null) {
            robot.disconnect();
            robotClients.remove(robotId);
            robotConfigs.remove(robotId);
            reconnectingRobots.remove(robotId);
            LOGGER.info("Robot {} disconnected and removed", robotId);
        }

    }

    /**
     * 断开所有机器人
     */
    public void disconnectAllRobots() {
        LOGGER.info("Disconnecting all robots...");

        for (Map.Entry<Long, RobotClient> entry : robotClients.entrySet()) {
            entry.getValue().disconnect();
            LOGGER.debug("Robot {} disconnected", entry.getKey());
        }

        robotClients.clear();
        robotConfigs.clear();
        reconnectingRobots.clear();
        LOGGER.info("All robots disconnected");
    }

    /**
     * 获取机器人客户端
     */
    public RobotClient getRobot(long robotId) {
        return robotClients.get(robotId);
    }

    /**
     * 获取所有机器人客户端
     */
    public List<RobotClient> getAllRobots() {
        return new ArrayList<>(robotClients.values());
    }

    /**
     * 获取机器人数量
     */
    public int getRobotCount() {
        return robotClients.size();
    }

    /**
     * 检查心跳
     */
    void checkHeartbeats() {
        if (!running.get()) {
            return;
        }

        long currentTime = System.currentTimeMillis();
        long timeoutMs = Math.max(properties.getHeartbeatInterval() * 3, 60000);

        for (Map.Entry<Long, RobotClient> entry : robotClients.entrySet()) {
            Long id = entry.getKey();
            RobotClient robot = entry.getValue();
            if (!robot.isConnected()) {
                scheduleReconnect(id, robot);
                continue;
            }
            long lastHeartbeat = robot.getLastHeartbeatTime();
            if (lastHeartbeat <= 0) {
                continue;
            }
            long elapsed = currentTime - lastHeartbeat;
            if (elapsed <= timeoutMs) {
                continue;
            }
            LOGGER.warn("Robot {} heartbeat timeout ({} ms), scheduling reconnect", id, elapsed);
            scheduleReconnect(id, robot);
        }

    }

    /**
     * 报告统计信息
     */
    void reportStatistics() {
        if (!running.get()) {
            return;
        }

        long totalMessages = 0;
        long totalSent = 0;
        long totalRecv = 0;
        long connectedCount = 0;
        for (RobotClient robot : robotClients.values()) {
            totalMessages += robot.getMessageCount();
            totalSent += robot.getSendCount();
            totalRecv += robot.getRecvCount();
            if (robot.isConnected()) {
                connectedCount++;
            }
        }

        LOGGER.info("Robot statistics: total={}, connected={}, messages={}, sent={}, recv={}",
            robotClients.size(), connectedCount, totalMessages, totalSent, totalRecv);
    }

    private void scheduleReconnect(long robotId, RobotClient robot) {
        AtomicBoolean inProgress = reconnectingRobots.computeIfAbsent(robotId, new ReconnectFlagAllocator());
        if (!inProgress.compareAndSet(false, true)) {
            LOGGER.debug("Robot {} reconnect already in progress", robotId);
            return;
        }
        executorService.submit(new RobotReconnectTask(this, robotId, robot, inProgress));
    }

    /**
     * 执行重连（对齐原 submit lambda 逻辑）。
     *
     * @param robotId 机器人编号
     * @param robot 机器人客户端
     * @param inProgress 重连进行标记
     */
    void runReconnect(long robotId, RobotClient robot, AtomicBoolean inProgress) {
        try {
            RobotClientConfig baseConfig = robotConfigs.get(robotId);
            if (baseConfig == null) {
                LOGGER.warn("No configuration found for robot {}, skipping reconnect", robotId);
                return;
            }
            robot.disconnect();
            Thread.sleep(Math.max(500L, properties.getReconnectInterval()));
            RobotClientConfig runtimeConfig = prepareConfigForRobot(baseConfig);
            if (robot.connect(runtimeConfig)) {
                robotConfigs.put(robotId, runtimeConfig.copy());
                LOGGER.info("Robot {} reconnected successfully", robotId);
            } else {
                LOGGER.warn("Robot {} failed to reconnect", robotId);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            LOGGER.error("Robot {} reconnect interrupted", robotId, e);
        } catch (Exception e) {
            LOGGER.error("Robot {} failed to reconnect: {}", robotId, e.getMessage(), e);
        } finally {
            inProgress.set(false);
        }
    }

    /**
     * 更新服务器地址
     */
    void updateServerAddresses() {
        try {
            // 获取最新的登录服务器地址
            String loginHost = nacosServiceWatcher.getLoginServerHost();
            int loginPort = nacosServiceWatcher.getLoginServerPort();

            // 获取最新的网关服务器地址
            String gateHost = nacosServiceWatcher.getGateServerHost();
            int gatePort = nacosServiceWatcher.getGateServerPort();

            // 更新配置
            properties.getLoginServer().setHost(loginHost);
            properties.getLoginServer().setPort(loginPort);
            properties.getGateServer().setHost(gateHost);
            properties.getGateServer().setPort(gatePort);

            if (LOGGER.isDebugEnabled()) {
                LOGGER.debug("Updated server addresses from Nacos: login={}:{}, gate={}:{}",
                    loginHost, loginPort, gateHost, gatePort);
            }
        } catch (Exception e) {
            // 运行中服务可能暂时下线/切换，允许短暂失败；初始化阶段已做 fail-fast
            LOGGER.debug("Failed to update server addresses from Nacos: {}", e.getMessage());
        }
    }

    /**
     * 清理资源
     */
    public void cleanup() {
        running.set(false);

        disconnectAllRobots();

        // 停止 Nacos 服务监听
        try {
            nacosServiceWatcher.stop();
            LOGGER.info("Nacos service watcher stopped");
        } catch (Exception e) {
            LOGGER.error("Failed to stop Nacos service watcher", e);
        }

        executorService.shutdown();
        scheduledExecutor.shutdown();

        try {
            if (!executorService.awaitTermination(10, TimeUnit.SECONDS)) {
                executorService.shutdownNow();
            }

            if (!scheduledExecutor.awaitTermination(10, TimeUnit.SECONDS)) {
                scheduledExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            LOGGER.error("Interrupted while waiting for shutdown", e);
        }

        LOGGER.info("Robot client manager shutdown completed");
    }

    // Getter 方法
    public boolean isRunning() {
        return running.get();
    }

    public long getStartTime() {
        return startTime;
    }

    public long getUptime() {
        return running.get() ? System.currentTimeMillis() - startTime : 0;
    }
}
