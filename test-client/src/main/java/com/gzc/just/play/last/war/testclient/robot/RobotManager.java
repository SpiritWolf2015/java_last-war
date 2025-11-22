package com.gzc.just.play.last.war.testclient.robot;

import java.util.*;
import java.util.concurrent.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 机器人管理器 - 对应C++的CRobotMgr
 * 
 * 主要职责:
 * 1. 创建和管理多个机器人客户端
 * 2. 处理机器人的统一生命周期
 * 3. 提供统计和监控功能
 * 4. 处理网络连接和消息分发
 */
public class RobotManager {
    private static final Logger logger = LoggerFactory.getLogger(RobotManager.class);
    
    // 机器人集合
    private final Map<Long, RobotClient> robots = new ConcurrentHashMap<>();
    private final List<RobotClient> robotList = new CopyOnWriteArrayList<>();
    
    // 配置信息
    private final RobotManagerConfig config;
    
    // 状态统计
    private volatile long startTime = 0;
    private volatile long lastUpdateTime = 0;
    private final Map<RobotLoginState, Integer> loginStateStats = new ConcurrentHashMap<>();
    private final Map<RobotBattleState, Integer> battleStateStats = new ConcurrentHashMap<>();
    
    // 线程池
    private final ScheduledExecutorService executorService;
    private final ExecutorService messageExecutor;
    
    // 监听器
    private final List<RobotManagerListener> listeners = new CopyOnWriteArrayList<>();
    
    // 运行状态
    private volatile boolean running = false;
    private volatile int nextRobotId = 0;
    
    public RobotManager(RobotManagerConfig config) {
        this.config = config;
        this.executorService = Executors.newScheduledThreadPool(
            Math.max(1, config.getMaxConcurrentRobots() / 10)
        );
        this.messageExecutor = Executors.newFixedThreadPool(
            Math.max(1, config.getMaxConcurrentRobots() / 5)
        );
    }
    
    /**
     * 启动机器人管理器
     */
    public void start() {
        if (running) {
            logger.warn("RobotManager is already running");
            return;
        }
        
        running = true;
        startTime = System.currentTimeMillis();
        nextRobotId = config.getInitialRobotId();
        
        logger.info("RobotManager started with max {} robots", config.getMaxConcurrentRobots());
        
        // 启动心跳定时器
        startHeartbeat();
        
        fireManagerStarted();
    }
    
    /**
     * 停止机器人管理器
     */
    public void stop() {
        if (!running) {
            return;
        }
        
        running = false;
        logger.info("RobotManager stopping, {} robots active", robots.size());
        
        // 停止所有机器人
        robots.values().forEach(RobotClient::stop);
        robots.clear();
        robotList.clear();
        
        // 关闭线程池
        executorService.shutdown();
        messageExecutor.shutdown();
        
        try {
            if (!executorService.awaitTermination(10, TimeUnit.SECONDS)) {
                executorService.shutdownNow();
            }
            if (!messageExecutor.awaitTermination(10, TimeUnit.SECONDS)) {
                messageExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executorService.shutdownNow();
            messageExecutor.shutdownNow();
            Thread.currentThread().interrupt();
        }
        
        logger.info("RobotManager stopped");
        fireManagerStopped();
    }
    
    /**
     * 创建新的机器人
     */
    public RobotClient createRobot(RobotClientConfig config) {
        if (!running) {
            logger.warn("Cannot create robot, manager not running");
            return null;
        }
        
        if (robots.size() >= this.config.getMaxConcurrentRobots()) {
            logger.warn("Cannot create robot, maximum robots reached");
            return null;
        }
        
        long robotId = nextRobotId++;
        config.setRobotId(robotId);
        
        RobotClient robot = new RobotClient(this, config);
        robots.put(robotId, robot);
        robotList.add(robot);
        
        // 启动机器人
        messageExecutor.execute(robot::start);
        
        logger.info("Robot created: {} (total: {})", robotId, robots.size());
        fireRobotCreated(robot);
        
        return robot;
    }
    
    /**
     * 创建多个机器人
     */
    public List<RobotClient> createRobots(int count, RobotClientConfig templateConfig) {
        List<RobotClient> createdRobots = new ArrayList<>();
        
        for (int i = 0; i < count; i++) {
            RobotClientConfig config = new RobotClientConfig();
            config.setUsername(templateConfig.getUsername() + "_" + (nextRobotId + i));
            config.setPassword(templateConfig.getPassword());
            config.setNickname(templateConfig.getNickname() + "_" + (nextRobotId + i));
            config.setSex(templateConfig.getSex());
            config.setHeaderId(templateConfig.getHeaderId());
            config.setLoginServerHost(templateConfig.getLoginServerHost());
            config.setLoginServerPort(templateConfig.getLoginServerPort());
            config.setPlatformId(templateConfig.getPlatformId());
            
            RobotClient robot = createRobot(config);
            if (robot != null) {
                createdRobots.add(robot);
            }
        }
        
        logger.info("Created {} robots", createdRobots.size());
        return createdRobots;
    }
    
    /**
     * 删除机器人
     */
    public void removeRobot(long robotId) {
        RobotClient robot = robots.remove(robotId);
        if (robot != null) {
            robotList.remove(robot);
            robot.stop();
            logger.info("Robot removed: {} (remaining: {})", robotId, robots.size());
            fireRobotRemoved(robot);
        }
    }
    
    /**
     * 获取机器人
     */
    public RobotClient getRobot(long robotId) {
        return robots.get(robotId);
    }
    
    /**
     * 获取所有机器人
     */
    public List<RobotClient> getAllRobots() {
        return new ArrayList<>(robotList);
    }
    
    /**
     * 获取机器人总数
     */
    public int getRobotCount() {
        return robots.size();
    }
    
    /**
     * 启动心跳定时器
     */
    private void startHeartbeat() {
        executorService.scheduleAtFixedRate(
            this::doHeartbeat,
            1000,
            1000,
            TimeUnit.MILLISECONDS
        );
    }
    
    /**
     * 执行心跳
     */
    private void doHeartbeat() {
        if (!running) {
            return;
        }
        
        long currentTime = System.currentTimeMillis();
        
        // 更新统计信息
        updateStatistics();
        
        // 执行所有机器人的心跳
        for (RobotClient robot : robotList) {
            try {
                robot.heartbeat(currentTime);
            } catch (Exception e) {
                logger.error("Error in heartbeat for robot {}", robot.getRobotId(), e);
            }
        }
        
        lastUpdateTime = currentTime;
    }
    
    /**
     * 更新统计信息
     */
    private void updateStatistics() {
        // 清空统计
        loginStateStats.clear();
        battleStateStats.clear();
        
        // 统计各状态的机器人数量
        for (RobotClient robot : robotList) {
            loginStateStats.merge(robot.getLoginState(), 1, Integer::sum);
            battleStateStats.merge(robot.getBattleState(), 1, Integer::sum);
        }
        
        fireStatisticsUpdated();
    }
    
    /**
     * 获取登录状态统计
     */
    public Map<RobotLoginState, Integer> getLoginStateStatistics() {
        return new ConcurrentHashMap<>(loginStateStats);
    }
    
    /**
     * 获取战斗状态统计
     */
    public Map<RobotBattleState, Integer> getBattleStateStatistics() {
        return new ConcurrentHashMap<>(battleStateStats);
    }
    
    /**
     * 获取已连接的机器人数
     */
    public int getConnectedRobotCount() {
        return (int) robotList.stream()
            .filter(RobotClient::isConnected)
            .count();
    }
    
    /**
     * 获取在战斗中的机器人数
     */
    public int getInBattleRobotCount() {
        return (int) robotList.stream()
            .filter(r -> r.getBattleState() == RobotBattleState.IN_BATTLE_NOW)
            .count();
    }
    
    // ==================== 事件处理 ====================
    
    public void addListener(RobotManagerListener listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }
    
    public void removeListener(RobotManagerListener listener) {
        listeners.remove(listener);
    }
    
    private void fireManagerStarted() {
        listeners.forEach(l -> {
            try {
                l.onManagerStarted(this);
            } catch (Exception e) {
                logger.error("Error in onManagerStarted listener", e);
            }
        });
    }
    
    private void fireManagerStopped() {
        listeners.forEach(l -> {
            try {
                l.onManagerStopped(this);
            } catch (Exception e) {
                logger.error("Error in onManagerStopped listener", e);
            }
        });
    }
    
    private void fireRobotCreated(RobotClient robot) {
        listeners.forEach(l -> {
            try {
                l.onRobotCreated(this, robot);
            } catch (Exception e) {
                logger.error("Error in onRobotCreated listener", e);
            }
        });
    }
    
    private void fireRobotRemoved(RobotClient robot) {
        listeners.forEach(l -> {
            try {
                l.onRobotRemoved(this, robot);
            } catch (Exception e) {
                logger.error("Error in onRobotRemoved listener", e);
            }
        });
    }
    
    private void fireStatisticsUpdated() {
        listeners.forEach(l -> {
            try {
                l.onStatisticsUpdated(this);
            } catch (Exception e) {
                logger.error("Error in onStatisticsUpdated listener", e);
            }
        });
    }
    
    // ==================== Getter/Setter ====================
    
    public boolean isRunning() {
        return running;
    }
    
    public long getStartTime() {
        return startTime;
    }
    
    public long getLastUpdateTime() {
        return lastUpdateTime;
    }
    
    public long getUptime() {
        return running ? (System.currentTimeMillis() - startTime) : 0;
    }
    
    public RobotManagerConfig getConfig() {
        return config;
    }
    
    @Override
    public String toString() {
        return "RobotManager{" +
                "robotCount=" + robots.size() +
                ", running=" + running +
                ", uptime=" + getUptime() + "ms" +
                '}';
    }
}
