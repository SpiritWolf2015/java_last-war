package com.gzc.just.play.last.war.robotclient;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.inject.Inject;
import javax.inject.Singleton;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.actor.ProcessStateChannel;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.common.scanner.MessageDeserializerScanner;
import com.gzc.just.play.last.war.common.scanner.MessageHandlerScanner;
import com.gzc.just.play.last.war.robotclient.global.RobotCommandSink;

/**
 * 机器人客户端管理器
 * 基于C++ RobotMgr类实现
 */
@Singleton
public class RobotClientManager implements ProcessService {
    private static final Logger LOGGER = LoggerFactory.getLogger(RobotClientManager.class);

    RobotClientProperties properties;

    MessageHandlerScanner messageHandlerScanner;

    MessageDeserializerScanner messageDeserializerScanner;

    NacosServiceWatcher nacosServiceWatcher;

    /** 由图构造的默认实例，进程级依赖由装配入口经 configure 注入。 */
    @Inject
    public RobotClientManager() {
    }

    // 状态
    /** 运行状态：只由全局 actor 线程独占读写。 */
    private boolean running = false;

    /** 启动时间：只由全局 actor 线程独占读写。 */
    private long startTime = 0L;

    // 机器人客户端列表
    private final Map<Long, RobotClient> robotClients = new HashMap<>();

    private final Map<Long, RobotClientConfig> robotConfigs = new HashMap<>();

    /** 重连就绪时间戳：只由全局 actor 线程独占读写。 */
    private final Map<Long, Long> pendingReconnects = new HashMap<>();

    /** 单 owner 命令通道：由图入口在 start() 之前注入。 */
    private RobotCommandSink globalActor;

    /** 机器人客户端状态的唯一 owner 命令通道，由图入口显式注入。 */
    private ProcessStateChannel stateChannel;

    /** tick 驱动注册通道，由图入口显式注入。 */
    private RobotCommandSink tickSink;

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

    /** 由图入口在全局 actor 启动前注入单 owner 命令通道。 */
    public void setGlobalActor(RobotCommandSink globalActor) {
        this.globalActor = globalActor;
    }

    /** 由图入口注入机器人客户端状态通道与 tick 驱动通道。 */
    public void configureStateChannel(ProcessStateChannel stateChannel, RobotCommandSink tickSink) {
        this.stateChannel = stateChannel;
        this.tickSink = tickSink;
    }

    public void initialize() {
        if (!properties.isEnabled()) {
            LOGGER.info("Robot client is disabled, skipping initialization");
            return;
        }

        LOGGER.info("Initializing robot client manager...");

        running = true;
        startTime = System.currentTimeMillis();

        // 初始化 Nacos 服务发现（强制）：就绪判定改 tick 驱动 + 回调，后续动作在全局 actor 上继续
        nacosServiceWatcher.start();
        LOGGER.info("Nacos service watcher started");
        nacosServiceWatcher.awaitTcpReady("login-server", properties.getServiceWaitTimeoutMs(),
            new LoginServerReadyCallback(this));

        // 三类原执行器收敛为全局 actor 的 tick 驱动（去掉 sleep 循环，任务体只在 owner 线程内执行）
        globalActor.registerPeriodicTask(30_000L, new HeartbeatCheckTask(this));
        globalActor.registerPeriodicTask(60_000L, new StatisticsReportTask(this));
        globalActor.registerPeriodicTask(30_000L, new ServerAddressUpdateTask(this));
        globalActor.registerPeriodicTask(1_000L, new RobotReconnectTask(this));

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
            messageDeserializerScanner,
            stateChannel,
            tickSink);
        RobotClientConfig runtimeConfig = prepareConfigForRobot(config);
        robot.connect(runtimeConfig, new RobotConnectDoneCallback(this, robot, runtimeConfig, false));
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
            pendingReconnects.remove(robotId);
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
        pendingReconnects.clear();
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
        if (!running) {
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
        if (!running) {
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

    /** 标记重连就绪时间，由 tick 驱动任务在 owner 线程内执行，SHALL NOT 用 Thread.sleep 阻塞单线程队列。 */
    void scheduleReconnect(long robotId, RobotClient robot) {
        if (pendingReconnects.containsKey(robotId)) {
            LOGGER.debug("Robot {} reconnect already in progress", robotId);
            return;
        }
        long delay = Math.max(500L, properties.getReconnectInterval());
        pendingReconnects.put(robotId, System.currentTimeMillis() + delay);
    }

    /** 按时间判断执行到期重连（替代原 Thread.sleep 异步任务）。 */
    void runDueReconnects(long nowMillis) {
        List<Long> due = new ArrayList<>();
        for (Map.Entry<Long, Long> entry : pendingReconnects.entrySet()) {
            if (nowMillis >= entry.getValue()) {
                due.add(entry.getKey());
            }
        }
        for (Long robotId : due) {
            pendingReconnects.remove(robotId);
            RobotClient robot = robotClients.get(robotId);
            if (robot == null) {
                continue;
            }
            runReconnect(robotId, robot);
        }
    }

    /**
     * 执行重连（原主体逐字保留，去掉 Thread.sleep 与原子标记）。
     *
     * @param robotId 机器人编号
     * @param robot 机器人客户端
     */
    void runReconnect(long robotId, RobotClient robot) {
        try {
            RobotClientConfig baseConfig = robotConfigs.get(robotId);
            if (baseConfig == null) {
                LOGGER.warn("No configuration found for robot {}, skipping reconnect", robotId);
                return;
            }
            robot.disconnect();
            RobotClientConfig runtimeConfig = prepareConfigForRobot(baseConfig);
            robot.connect(runtimeConfig, new RobotConnectDoneCallback(this, robot, runtimeConfig, true));
        } catch (Exception e) {
            LOGGER.error("Robot {} failed to reconnect: {}", robotId, e.getMessage(), e);
        }
    }
    /** 机器人连接结果回投入口，仅在 robot 全局 actor 内执行。 */
    public void onRobotConnectDone(RobotClient robot, RobotClientConfig runtimeConfig, boolean reconnect,
        boolean ok) {
        if (!ok) {
            if (reconnect) {
                LOGGER.warn("Robot {} failed to reconnect", robot.getRobotId());
            } else {
                LOGGER.error("Failed to create robot {}", robot.getRobotId());
            }
            return;
        }
        robotClients.put(robot.getRobotId(), robot);
        robotConfigs.put(robot.getRobotId(), runtimeConfig.copy());
        pendingReconnects.remove(robot.getRobotId());
        if (reconnect) {
            LOGGER.info("Robot {} reconnected successfully", robot.getRobotId());
        } else {
            LOGGER.info("Robot {} created and connected", robot.getRobotId());
        }
    }

    /** login-server 就绪回调入口，仅在 robot 全局 actor 内执行。 */
    public void onLoginServerReady(com.gzc.just.play.last.war.common.distributed.ServiceInstance instance) {
        if (instance == null) {
            LOGGER.error("Robot client requires Nacos tcpReady instances, but service discovery is not ready.");
            return;
        }
        updateServerAddresses();
    }

    /**
     * 更新服务器地址：结果快照经具名回调在全局 actor 上发布。
     */
    void updateServerAddresses() {
        try {
            nacosServiceWatcher.queryServerEndpoints(new ServerEndpointsCallback(this));
        } catch (Exception e) {
            // 运行中服务可能暂时下线/切换，允许短暂失败
            LOGGER.debug("Failed to update server addresses from Nacos: {}", e.getMessage());
        }
    }

    /** 地址快照回调入口，仅在 robot 全局 actor 内执行。 */
    public void applyServerAddresses(ServerEndpointSnapshot snapshot) {
        properties.getLoginServer().setHost(snapshot.getLoginHost());
        properties.getLoginServer().setPort(snapshot.getLoginPort());
        properties.getGateServer().setHost(snapshot.getGateHost());
        properties.getGateServer().setPort(snapshot.getGatePort());

        if (LOGGER.isDebugEnabled()) {
            LOGGER.debug("Updated server addresses from Nacos: login={}:{}, gate={}:{}",
                snapshot.getLoginHost(), snapshot.getLoginPort(), snapshot.getGateHost(), snapshot.getGatePort());
        }
    }

    /**
     * 清理资源
     */
    public void cleanup() {
        running = false;

        disconnectAllRobots();

        // 停止 Nacos 服务监听
        try {
            nacosServiceWatcher.stop();
            LOGGER.info("Nacos service watcher stopped");
        } catch (Exception e) {
            LOGGER.error("Failed to stop Nacos service watcher", e);
        }

        pendingReconnects.clear();

        LOGGER.info("Robot client manager shutdown completed");
    }

    // Getter 方法
    public boolean isRunning() {
        return running;
    }

    public long getStartTime() {
        return startTime;
    }

    public long getUptime() {
        return running ? System.currentTimeMillis() - startTime : 0;
    }
}
