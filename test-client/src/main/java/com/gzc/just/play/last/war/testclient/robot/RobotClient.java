package com.gzc.just.play.last.war.testclient.robot;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 机器人客户端 - 对应C++的CCClient
 * 
 * 主要职责:
 * 1. 管理单个机器人的网络连接
 * 2. 处理登录、进入战斗等业务逻辑
 * 3. 发送和接收消息
 * 4. 管理机器人状态
 */
public class RobotClient {
    private static final Logger logger = LoggerFactory.getLogger(RobotClient.class);
    
    private final RobotClientConfig config;
    private final RobotManager robotManager;
    private final long robotId;
    
    // 连接状态
    private volatile RobotLoginState loginState = RobotLoginState.NONE;
    private volatile RobotBattleState battleState = RobotBattleState.NONE;
    private volatile RobotAskState askState = RobotAskState.ASK_NONE;
    
    // 网络连接信息
    private volatile int nsId = -1;
    private volatile int ssId = -1;
    private String token = "";
    private String gateIp = "";
    private int gatePort = 0;
    
    // 用户信息
    private long userGuid = 0;
    private int mapId = 0;
    private long battleId = 0;
    private List<Integer> heroList = new CopyOnWriteArrayList<>();
    private int selectedHeroId = -1;
    
    // 战斗信息
    private int seatPosition = -1;
    private Map<Integer, Object> gameObjects = new ConcurrentHashMap<>();
    private AtomicBoolean isConnected = new AtomicBoolean(false);
    private AtomicBoolean isSendConnect = new AtomicBoolean(false);
    
    // 事件监听器
    private List<RobotClientListener> listeners = new CopyOnWriteArrayList<>();
    
    // 心跳和超时
    private long lastHeartbeatTime = 0;
    private long lastActivityTime = System.currentTimeMillis();
    private final long connectionTimeout;
    
    // 消息队列
    private final BlockingQueue<RobotMessage> messageQueue = new LinkedBlockingQueue<>(1000);
    private volatile boolean running = false;
    
    public RobotClient(RobotManager robotManager, RobotClientConfig config) {
        this.robotManager = robotManager;
        this.config = config;
        this.robotId = config.getRobotId();
        this.connectionTimeout = config.getConnectionTimeout();
    }
    
    /**
     * 启动机器人客户端
     */
    public void start() {
        if (running) {
            logger.warn("Robot client {} is already running", robotId);
            return;
        }
        
        running = true;
        logger.info("Starting robot client: {}", robotId);
        
        // 连接到登录服务器
        connect();
    }
    
    /**
     * 停止机器人客户端
     */
    public void stop() {
        if (!running) {
            return;
        }
        
        running = false;
        logger.info("Stopping robot client: {}", robotId);
        
        messageQueue.clear();
        gameObjects.clear();
        listeners.clear();
        
        disconnect();
    }
    
    /**
     * 连接到登录服务器
     */
    private void connect() {
        if (isConnected.get()) {
            logger.warn("Robot {} is already connected", robotId);
            return;
        }
        
        try {
            setLoginState(RobotLoginState.LS_CONNECTING);
            // 这里应该建立实际的TCP连接，暂时模拟
            // 在真实实现中，应该使用Netty创建连接
            setLoginState(RobotLoginState.LS_CONNECTED);
            isConnected.set(true);
            isSendConnect.set(true);
            lastActivityTime = System.currentTimeMillis();
            
            fireConnected();
            
            logger.info("Robot {} connected to login server", robotId);
        } catch (Exception e) {
            logger.error("Failed to connect robot {}", robotId, e);
            fireError("Connection failed", e);
        }
    }
    
    /**
     * 断开连接
     */
    private void disconnect() {
        if (!isConnected.getAndSet(false)) {
            return;
        }
        
        try {
            // 清理连接资源
            isConnected.set(false);
            isSendConnect.set(false);
            setLoginState(RobotLoginState.NONE);
            setBattleState(RobotBattleState.NONE);
            
            fireDisconnected();
            
            logger.info("Robot {} disconnected", robotId);
        } catch (Exception e) {
            logger.error("Error during disconnect for robot {}", robotId, e);
        }
    }
    
    /**
     * 发送消息
     */
    public void sendMessage(int messageId, byte[] data) {
        if (!isConnected.get()) {
            logger.warn("Cannot send message, robot {} not connected", robotId);
            return;
        }
        
        try {
            RobotMessage message = new RobotMessage(messageId, data);
            messageQueue.offer(message, 5, TimeUnit.SECONDS);
            lastActivityTime = System.currentTimeMillis();
        } catch (InterruptedException e) {
            logger.error("Failed to send message for robot {}", robotId, e);
            Thread.currentThread().interrupt();
        }
    }
    
    /**
     * 接收消息
     */
    public void onMessageReceived(int messageId, byte[] data) {
        lastActivityTime = System.currentTimeMillis();
        fireMessageReceived(messageId, data);
    }
    
    /**
     * 心跳更新
     */
    public void heartbeat(long currentTime) {
        if (!isConnected.get()) {
            return;
        }
        
        // 检查连接超时
        if (currentTime - lastActivityTime > connectionTimeout) {
            logger.warn("Robot {} connection timeout", robotId);
            disconnect();
            return;
        }
        
        // 发送心跳包
        if (currentTime - lastHeartbeatTime > 30000) {
            // sendHeartbeat();
            lastHeartbeatTime = currentTime;
        }
    }
    
    // ==================== 状态管理 ====================
    
    public RobotLoginState getLoginState() {
        return loginState;
    }
    
    private void setLoginState(RobotLoginState newState) {
        RobotLoginState oldState = this.loginState;
        if (oldState != newState) {
            this.loginState = newState;
            fireLoginStateChanged(oldState, newState);
        }
    }
    
    public RobotBattleState getBattleState() {
        return battleState;
    }
    
    private void setBattleState(RobotBattleState newState) {
        RobotBattleState oldState = this.battleState;
        if (oldState != newState) {
            this.battleState = newState;
            fireBattleStateChanged(oldState, newState);
        }
    }
    
    public RobotAskState getAskState() {
        return askState;
    }
    
    public void setAskState(RobotAskState newState) {
        RobotAskState oldState = this.askState;
        if (oldState != newState) {
            this.askState = newState;
            fireAskStateChanged(oldState, newState);
        }
    }
    
    // ==================== 事件处理 ====================
    
    public void addListener(RobotClientListener listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }
    
    public void removeListener(RobotClientListener listener) {
        listeners.remove(listener);
    }
    
    private void fireConnected() {
        listeners.forEach(l -> {
            try {
                l.onConnected(this);
            } catch (Exception e) {
                logger.error("Error in onConnected listener", e);
            }
        });
    }
    
    private void fireDisconnected() {
        listeners.forEach(l -> {
            try {
                l.onDisconnected(this);
            } catch (Exception e) {
                logger.error("Error in onDisconnected listener", e);
            }
        });
    }
    
    private void fireLoginStateChanged(RobotLoginState oldState, RobotLoginState newState) {
        listeners.forEach(l -> {
            try {
                l.onLoginStateChanged(this, oldState, newState);
            } catch (Exception e) {
                logger.error("Error in onLoginStateChanged listener", e);
            }
        });
    }
    
    private void fireBattleStateChanged(RobotBattleState oldState, RobotBattleState newState) {
        listeners.forEach(l -> {
            try {
                l.onBattleStateChanged(this, oldState, newState);
            } catch (Exception e) {
                logger.error("Error in onBattleStateChanged listener", e);
            }
        });
    }
    
    private void fireAskStateChanged(RobotAskState oldState, RobotAskState newState) {
        listeners.forEach(l -> {
            try {
                l.onAskStateChanged(this, oldState, newState);
            } catch (Exception e) {
                logger.error("Error in onAskStateChanged listener", e);
            }
        });
    }
    
    private void fireMessageReceived(int messageId, byte[] data) {
        listeners.forEach(l -> {
            try {
                l.onMessageReceived(this, messageId, data);
            } catch (Exception e) {
                logger.error("Error in onMessageReceived listener", e);
            }
        });
    }
    
    private void fireError(String errorMessage, Throwable exception) {
        listeners.forEach(l -> {
            try {
                l.onError(this, errorMessage, exception);
            } catch (Exception e) {
                logger.error("Error in onError listener", e);
            }
        });
    }
    
    private void fireEnterBattle(long battleId) {
        listeners.forEach(l -> {
            try {
                l.onEnterBattle(this, battleId);
            } catch (Exception e) {
                logger.error("Error in onEnterBattle listener", e);
            }
        });
    }
    
    private void fireLeaveBattle(long battleId) {
        listeners.forEach(l -> {
            try {
                l.onLeaveBattle(this, battleId);
            } catch (Exception e) {
                logger.error("Error in onLeaveBattle listener", e);
            }
        });
    }
    
    // ==================== Getter/Setter ====================
    
    public long getRobotId() {
        return robotId;
    }
    
    public RobotClientConfig getConfig() {
        return config;
    }
    
    public int getNsId() {
        return nsId;
    }
    
    public void setNsId(int nsId) {
        this.nsId = nsId;
    }
    
    public int getSsId() {
        return ssId;
    }
    
    public void setSsId(int ssId) {
        this.ssId = ssId;
    }
    
    public String getToken() {
        return token;
    }
    
    public void setToken(String token) {
        this.token = token;
    }
    
    public String getGateIp() {
        return gateIp;
    }
    
    public void setGateIp(String gateIp) {
        this.gateIp = gateIp;
    }
    
    public int getGatePort() {
        return gatePort;
    }
    
    public void setGatePort(int gatePort) {
        this.gatePort = gatePort;
    }
    
    public long getUserGuid() {
        return userGuid;
    }
    
    public void setUserGuid(long userGuid) {
        this.userGuid = userGuid;
    }
    
    public int getMapId() {
        return mapId;
    }
    
    public void setMapId(int mapId) {
        this.mapId = mapId;
    }
    
    public long getBattleId() {
        return battleId;
    }
    
    public void setBattleId(long battleId) {
        this.battleId = battleId;
        if (battleId > 0) {
            fireEnterBattle(battleId);
        } else {
            fireLeaveBattle(battleId);
        }
    }
    
    public List<Integer> getHeroList() {
        return new ArrayList<>(heroList);
    }
    
    public void setHeroList(List<Integer> heroList) {
        this.heroList = new CopyOnWriteArrayList<>(heroList);
    }
    
    public int getSelectedHeroId() {
        return selectedHeroId;
    }
    
    public void setSelectedHeroId(int heroId) {
        this.selectedHeroId = heroId;
    }
    
    public int getSeatPosition() {
        return seatPosition;
    }
    
    public void setSeatPosition(int position) {
        this.seatPosition = position;
    }
    
    public boolean isConnected() {
        return isConnected.get();
    }
    
    public boolean isRunning() {
        return running;
    }
    
    @Override
    public String toString() {
        return "RobotClient{" +
                "robotId=" + robotId +
                ", username='" + config.getUsername() + '\'' +
                ", loginState=" + loginState +
                ", battleState=" + battleState +
                ", isConnected=" + isConnected.get() +
                '}';
    }
    
    /**
     * 内部消息类
     */
    public static class RobotMessage {
        public final int messageId;
        public final byte[] data;
        
        public RobotMessage(int messageId, byte[] data) {
            this.messageId = messageId;
            this.data = data;
        }
    }
}
