package com.gzc.just.play.last.war.common.connection;

import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.cs.cstogs.CSToGS;
import com.gzc.just.play.last.war.protobuf.gs.gstoss.GSToSS;
import com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS;
import com.gzc.just.play.last.war.protobuf.gs.gstocs.GSToCS;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.google.protobuf.InvalidProtocolBufferException;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.common.thread.VirtualExecutors;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.*;

import java.util.concurrent.atomic.AtomicBoolean;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;




/**
 * Server connection manager
 * Manages TCP connections between servers, providing connection pools, heartbeat detection and reconnection functionality
 */
/**
 * 服务器间连接管理器。
 *
 * 不再声明为 {@code @Component} 单例：一个实例只服务**一个本地服务器角色**。
 * all-in-one 下多个角色共用同一个 Spring 上下文，若共用同一份实例，
 * 连接池（按远端 ServerType 聚合）会让 gate 与 scene 复用同一条到 central 的连接，
 * 于是"这条连接属于谁"无从表达（连带导致心跳目标、消息处理器归属都要打补丁）。
 * 现在由各服务器模块用 {@code @Bean} 产出带名字的实例，按角色注入。
 *
 * 资源约束：{@code NioEventLoopGroup} 默认是 {@code 2 × CPU} 线程，多实例会成倍膨胀；
 * 因此构造时优先复用进程级共享组 {@link SharedServerConnectionEventLoopGroup}，
 * 拿不到共享组时才自建，且自建固定 1 个线程。共享组不由本实例关闭。
 */
public class ServerConnectionManager {

    /** 角色名取值（与构造入参 roleName 对应） */
    private static final String ROLE_SCENE = "scene";
    private static final String ROLE_CENTRAL = "central";

    
    /**
     * Message handler interface for server-to-server messages
     */
    public interface ServerMessageHandler {
        /**
         * 本服务器是否拥有这条消息——即本服务器的 {@link com.gzc.just.play.last.war.common.handler.MessageHandlerManager} 中
         * 存在 (发送方 namespace, msgId) 对应的 handler。
         *
         * 判定必须查注册表，SHALL NOT 依赖注册顺序或 msgId 硬编码白名单：
         * 不同 proto 命名空间的 msgId 数值段重叠，只有 (namespace, msgId) 二元组才是唯一键。
         */
        boolean owns(ServerType sourceType, int messageId);

        /**
         * 处理一条已确认归属本服务器的服务器间消息。
         */
        void handle(ServerType sourceType, int messageId, byte[] messageData, ChannelHandlerContext ctx);
    }

    /**
     * 服务器间消息处理器表：本地服务器身份 -> 处理器。
     *
     * all-in-one 下所有服务器共用一个 Spring 上下文，因而共用一个 ServerConnectionManager，
     * 到 CentralServer 的物理连接也只有一条：GateServer 的 CSToGS 登录/配置回包与
     * SceneServer 的 CSToSS 配置下发会走同一条连接抵达，入站时无法按 channel 区分归属。
     *
     * 因此路由方式与客户端消息分发保持一致：以 (发送方 namespace, msgId) 为键，
     * 询问每个已注册的本地服务器“你有没有这个 handler”，唯一归属者消费；
     * 0 个归属 -> ERROR 丢弃；多个归属 -> ERROR 拒绝投递（不静默挑一个，避免误投）。
     */
    private final Map<ServerType, ServerMessageHandler> serverMessageHandlers = new ConcurrentHashMap<>();
    
    private static final Logger log = LoggerFactory.getLogger(ServerConnectionManager.class);
    /**
     * GateServer 角色的心跳请求表：对齐 C++ 的 CheckCSConnect / CheckSSConnect——
     * CENTRAL_SERVER 发 {@code GSToCS.Asking}(8193)、SCENE_SERVER 发 {@code GSToSS.AskPing}(16385)。
     * LoginServer / BalanceServer 不在表内，即不发心跳（C++ 中二者既没有 CheckCSConnect
     * 也没有 CheckSSConnect，Gate 到 Balance 只有 GSToBS::ReportAllClientInf 负载上报）。
     */
    private static final Map<ServerType, Integer> GATE_HEARTBEAT_REQUEST_MSG_IDS = Map.of(
            ServerType.CENTRAL_SERVER, GSToCS.MsgID.eMsgToCSFromGS_AskPing_VALUE,   // 8193
            ServerType.SCENE_SERVER, GSToSS.MsgID.eMsgToSSFromGS_AskPing_VALUE      // 16385
    );

    /**
     * SceneServer 角色的心跳请求表：对齐 C++ `SSWorkThreadMgr::CheckCSConnect()`（SSWorkThreadMgr.cpp:249-253），
     * 只向 CentralServer 发 {@code SSToCS.AskPing}(8193)，回包是 {@code CSToSS.PingRet}(16385)。
     */
    private static final Map<ServerType, Integer> SCENE_HEARTBEAT_REQUEST_MSG_IDS = Map.of(
            ServerType.CENTRAL_SERVER, SSToCS.MsgID.eMsgToCSFromSS_AskPing_VALUE    // 8193
    );

    /**
     * 心跳请求表按本实例的角色选取：scene 走 SS→CS，其余（gate）走 GS→CS / GS→SS。
     *
     * CentralServer 在 C++ 中不主动发起心跳（只有 GS / SS 会 ping 它），因此 central 角色返回空表。
     */
    private Map<ServerType, Integer> heartbeatRequestMsgIds() {
        if (ROLE_SCENE.equals(roleName)) {
            return SCENE_HEARTBEAT_REQUEST_MSG_IDS;
        }
        if (ROLE_CENTRAL.equals(roleName)) {
            return Map.of();
        }
        return GATE_HEARTBEAT_REQUEST_MSG_IDS;
    }

    /**
     * 心跳回包 msgId 按“本角色 + 对端”选取：
     * scene←central 是 {@code CSToSS.PingRet}(16385)，其余都是 24577
     * （{@code CSToGS.AskPing} 或 {@code SSToGS.AskPingRet}）。
     */
    private int heartbeatResponseMsgId(ServerType serverType) {
        if (ROLE_SCENE.equals(roleName) && serverType == ServerType.CENTRAL_SERVER) {
            return CSToSS.MsgId.eMsgToSSFromCS_AskPingRet_VALUE;   // 16385
        }
        return HEARTBEAT_RESPONSE_MSG_ID;                          // 24577
    }
    private static final int HEARTBEAT_REQUEST_MSG_ID = GSToCS.MsgID.eMsgToCSFromGS_AskPing_VALUE;
    private static final int HEARTBEAT_RESPONSE_MSG_ID = CSToGS.MsgID.eMsgToGSFromCS_AskPingRet_VALUE;

    /**
     * 连接状态机（状态驱动，而不是在业务发包路径里同步重连/刷屏）。
     */
    public enum ConnectionState {
        UNCONFIGURED,
        DISCOVERED,
        CONNECTING,
        CONNECTED,
        BACKOFF
    }

    private static final class ConnectionFsm {
        private final AtomicReference<ConnectionState> state = new AtomicReference<>(ConnectionState.UNCONFIGURED);
        private final AtomicInteger failures = new AtomicInteger(0);
        private volatile ServerConfig config;
        private volatile ScheduledFuture<?> scheduled;

        ConnectionState getState() {
            return state.get();
        }
    }

    // Connection pool management
    private final ConcurrentHashMap<ServerType, ConnectionPool> connectionPools = new ConcurrentHashMap<>();


    
    // Heartbeat/backoff scheduling (virtual-thread scheduler; no dedicated platform threads)
    /** 本实例归属的服务器角色（gate / scene / central），用于日志与线程命名 */
    private final String roleName;

    /** 自建的才关闭；复用共享组时不关 */
    private final boolean ownsWorkerGroup;

    private final ScheduledExecutorService scheduler;



    private final AtomicBoolean heartbeatStarted = new AtomicBoolean(false);
    private volatile ScheduledFuture<?> heartbeatTask;


    // Connection status monitoring
    private final ConcurrentHashMap<ServerType, AtomicBoolean> connectionStatus = new ConcurrentHashMap<>();

    // Server configurations
    private final Map<ServerType, ServerConfig> serverConfigs = new ConcurrentHashMap<>();

    // Per-server state machine
    private final ConcurrentHashMap<ServerType, ConnectionFsm> fsms = new ConcurrentHashMap<>();

    // Per-server onConnected callbacks (e.g. Gate->Scene AskRegiste)
    private final ConcurrentHashMap<ServerType, CopyOnWriteArrayList<Consumer<Channel>>> onConnectedCallbacks = new ConcurrentHashMap<>();
    
    // Netty event loop group（共享组，或自建的单线程组）
    private final EventLoopGroup workerGroup;

    public ServerConnectionManager() {
        this("default", null);
    }

    /**
     * @param roleName          服务器角色名（gate / scene / central）
     * @param sharedWorkerGroup 进程级共享事件循环组；为 null 时自建单线程组
     */
    public ServerConnectionManager(String roleName, EventLoopGroup sharedWorkerGroup) {
        this.roleName = (roleName == null || roleName.isBlank()) ? "default" : roleName;
        this.ownsWorkerGroup = sharedWorkerGroup == null;
        // 自建时固定 1 线程：连接上只有 30s 一次心跳 + 少量业务包，默认 2×CPU 太浪费
        this.workerGroup = ownsWorkerGroup ? new NioEventLoopGroup(1) : sharedWorkerGroup;
        this.scheduler = VirtualExecutors.newVirtualScheduledExecutor(this.roleName + "-server-conn-scheduler");
    }

    public String getRoleName() {
        return roleName;
    }

    /** 容器关闭时释放自己的连接与调度器（共享 EventLoopGroup 由持有它的 bean 关闭） */
    @jakarta.annotation.PreDestroy
    public void destroy() {
        shutdown();
    }
    
    /**
     * Server type enumeration
     */
    public enum ServerType {
        GATE_SERVER("gate", 8002),
        LOGIN_SERVER("login", 8003),
        BALANCE_SERVER("balance", 8004),
        CENTRAL_SERVER("central", 8001),
        SCENE_SERVER("scene", 8005);
        
        private final String name;
        private final int defaultPort;
        
        ServerType(String name, int defaultPort) {
            this.name = name;
            this.defaultPort = defaultPort;
        }
        
        public String getName() {
            return name;
        }
        
        public int getDefaultPort() {
            return defaultPort;
        }
    }
    
    /**
     * Server configuration
     */
    public static class ServerConfig {
        private final String host;
        private final int port;
        private final int retryInterval;
        private final int maxRetries;
        
        public ServerConfig(String host, int port) {
            this(host, port, 5000, 3);
        }
        
        public ServerConfig(String host, int port, int retryInterval, int maxRetries) {
            this.host = host;
            this.port = port;
            this.retryInterval = retryInterval;
            this.maxRetries = maxRetries;
        }
        
        public String getHost() {
            return host;
        }
        
        public int getPort() {
            return port;
        }
        
        public int getRetryInterval() {
            return retryInterval;
        }
        
        public int getMaxRetries() {
            return maxRetries;
        }
    }
    
    /**
     * Connection pool
     */
    public static class ConnectionPool {
        private final ConcurrentLinkedQueue<Channel> connections = new ConcurrentLinkedQueue<>();
        private final AtomicInteger activeConnections = new AtomicInteger(0);
        private final int maxConnections;
        
        public ConnectionPool(int maxConnections) {
            this.maxConnections = maxConnections;
        }
        
        public Channel getConnection() {
            while (true) {
                Channel channel = connections.peek();
                if (channel == null) {
                    return null;
                }
                if (channel.isActive()) {
                    return channel;
                }
                connections.poll();
                decrementActiveConnectionsSafely();
            }
        }

        
        public boolean addConnection(Channel channel) {
            if (activeConnections.get() >= maxConnections) {
                return false;

            }
            connections.offer(channel);
            activeConnections.incrementAndGet();
            return true;
        }
        
        public void removeConnection(Channel channel) {
            if (connections.remove(channel)) {
                decrementActiveConnectionsSafely();
            }
        }
        
        public int getActiveConnections() {
            return activeConnections.get();
        }
        
        public void closeAll() {
            Channel channel;
            while ((channel = connections.poll()) != null) {
                if (channel.isOpen()) {
                    channel.close();
                }
                decrementActiveConnectionsSafely();
            }
        }
        
        private void decrementActiveConnectionsSafely() {
            activeConnections.updateAndGet(current -> current > 0 ? current - 1 : 0);
        }

    }
    
    /**
     * Register server configuration
     * @param serverType Server type
     * @param config Server configuration
     */
    public void registerServerConfig(ServerType serverType, ServerConfig config) {
        registerServerConfig(serverType, config, null);
    }

    /**
     * Register server configuration and optionally attach an onConnected callback.
     *
     * <p>This is state-machine driven: once config is registered, the connection manager will
     * transition to DISCOVERED and drive CONNECTING/CONNECTED/BACKOFF internally.</p>
     */
    public void registerServerConfig(ServerType serverType, ServerConfig config, Consumer<Channel> onConnected) {
        if (serverType == null || config == null) {
            return;
        }

        // Init pool/status only once
        connectionStatus.computeIfAbsent(serverType, k -> new AtomicBoolean(false));
        connectionPools.computeIfAbsent(serverType, k -> new ConnectionPool(10));

        if (onConnected != null) {
            onConnectedCallbacks.computeIfAbsent(serverType, k -> new CopyOnWriteArrayList<>()).add(onConnected);
        }

        ServerConfig oldConfig = serverConfigs.put(serverType, config);

        ConnectionFsm fsm = fsms.computeIfAbsent(serverType, k -> new ConnectionFsm());
        boolean configChanged = oldConfig == null
                || !Objects.equals(oldConfig.getHost(), config.getHost())
                || oldConfig.getPort() != config.getPort();

        fsm.config = config;

        if (configChanged) {
            // Config changed: drop old connections and restart from DISCOVERED
            ConnectionPool pool = connectionPools.get(serverType);
            if (pool != null) {
                pool.closeAll();
            }
            connectionStatus.get(serverType).set(false);
            transition(serverType, fsm, ConnectionState.DISCOVERED, "configChanged");
        } else {
            // Keep state, but ensure we are at least DISCOVERED
            if (fsm.getState() == ConnectionState.UNCONFIGURED) {
                transition(serverType, fsm, ConnectionState.DISCOVERED, "configured");
            }
        }

        driveState(serverType, fsm);
    }
    
    /**
     * Connect to server
     * @param serverType Server type
     * @return Connection Future
     */
    public CompletableFuture<Channel> connectToServer(ServerType serverType) {
        return connectToServer(serverType, serverConfigs.get(serverType));
    }
    
    /**
     * Connect to specified server
     * @param serverType Server type
     * @param config Server configuration
     * @return Connection Future
     */
    public CompletableFuture<Channel> connectToServer(ServerType serverType, ServerConfig config) {
        if (config == null) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Server config not found"));
        }
        
        CompletableFuture<Channel> future = new CompletableFuture<>();
        
        Bootstrap bootstrap = new Bootstrap();
        bootstrap.group(workerGroup)
                .channel(NioSocketChannel.class)
                .option(ChannelOption.TCP_NODELAY, true)
                .option(ChannelOption.SO_KEEPALIVE, true)
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 5000)
                .handler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) {
                        ch.pipeline()
                                .addLast("frameDecoder", new ServerToServerMessageDecoder())
                                .addLast("frameEncoder", new ServerToServerMessageEncoder())
                                .addLast("handler", new ServerConnectionHandler(serverType));
                    }
                });
        
        // Attempt connection
        bootstrap.connect(config.getHost(), config.getPort())
                .addListener((ChannelFuture connectFuture) -> {
                    if (connectFuture.isSuccess()) {
                        Channel channel = connectFuture.channel();
                        ConnectionPool pool = connectionPools.get(serverType);
                        if (pool.addConnection(channel)) {
                            connectionStatus.get(serverType).set(true);
                            future.complete(channel);
                            log.info("Successfully connected to {} server at {}:{}", 
                                     serverType.getName(), config.getHost(), config.getPort());
                        } else {
                            channel.close();
                            future.completeExceptionally(new RuntimeException("Connection pool is full"));
                        }
                    } else {
                        connectionStatus.get(serverType).set(false);
                        future.completeExceptionally(connectFuture.cause());
                        log.error("Failed to connect to {} server at {}:{}, cause: {}", 
                                  serverType.getName(), config.getHost(), config.getPort(), connectFuture.cause().getMessage());
                    }
                });
        
        return future;
    }

    private void transition(ServerType serverType, ConnectionFsm fsm, ConnectionState newState, String reason) {
        ConnectionState old = fsm.state.getAndSet(newState);
        if (old != newState) {
            log.info("[CONN_FSM] {} {} -> {} ({})", serverType.getName(), old, newState, reason);
        }
    }

    private void cancelScheduled(ConnectionFsm fsm) {
        ScheduledFuture<?> scheduled = fsm.scheduled;
        if (scheduled != null) {
            scheduled.cancel(false);
            fsm.scheduled = null;
        }
    }

    private long computeBackoffMs(ServerConfig config, int failures) {
        long base = Math.max(1000L, config.getRetryInterval());
        int exp = Math.min(6, Math.max(0, failures - 1));
        long delay = base * (1L << exp);
        return Math.min(30_000L, delay);
    }

    private void scheduleDrive(ServerType serverType, ConnectionFsm fsm, long delayMs, String reason) {
        cancelScheduled(fsm);
        fsm.scheduled = scheduler.schedule(() -> {
            try {
                driveState(serverType, fsm);
            } catch (Exception e) {
                log.error("[CONN_FSM] driveState failed: serverType={}, reason={}", serverType, reason, e);
            }
        }, delayMs, TimeUnit.MILLISECONDS);

    }


    private void fireOnConnected(ServerType serverType, Channel channel) {
        var callbacks = onConnectedCallbacks.get(serverType);
        if (callbacks == null || callbacks.isEmpty()) {
            return;
        }
        for (Consumer<Channel> cb : callbacks) {
            try {
                cb.accept(channel);
            } catch (Exception e) {
                log.error("[CONN_FSM] onConnected callback failed: serverType={} channel={}", serverType, channel.remoteAddress(), e);
            }
        }
    }

    private void driveState(ServerType serverType, ConnectionFsm fsm) {
        if (fsm == null) {
            return;
        }
        ServerConfig config = fsm.config;
        if (config == null) {
            transition(serverType, fsm, ConnectionState.UNCONFIGURED, "noConfig");
            return;
        }

        ConnectionState state = fsm.getState();
        if (state == ConnectionState.UNCONFIGURED) {
            transition(serverType, fsm, ConnectionState.DISCOVERED, "configured");
            state = ConnectionState.DISCOVERED;
        }

        if (state == ConnectionState.CONNECTED || state == ConnectionState.CONNECTING) {
            return;
        }

        // DISCOVERED / BACKOFF -> CONNECTING
        if (!fsm.state.compareAndSet(state, ConnectionState.CONNECTING)) {
            return;
        }
        cancelScheduled(fsm);

        connectToServer(serverType, config)
                .thenAccept(channel -> {
                    fsm.failures.set(0);
                    transition(serverType, fsm, ConnectionState.CONNECTED, "connectSuccess");
                    fireOnConnected(serverType, channel);
                })
                .exceptionally(throwable -> {
                    int failures = fsm.failures.incrementAndGet();
                    transition(serverType, fsm, ConnectionState.BACKOFF, "connectFail");
                    long delayMs = computeBackoffMs(config, failures);
                    scheduleDrive(serverType, fsm, delayMs, "backoff");
                    return null;
                });
    }

    /**
     * Get server connection
     * @param serverType Server type
     * @return Server connection
     */
    public Channel getConnection(ServerType serverType) {
        ConnectionPool pool = connectionPools.get(serverType);
        if (pool == null) {
            return null;
        }
        
        Channel channel = pool.getConnection();
        if (channel == null || !channel.isActive()) {
            return null;
        }

        return channel;
    }
    
    /**
     * Send message to a specific server type
     * @param serverType Target server type
     * @param msgId Message ID
     * @param msg Message body
     */
    // 限频：避免在高频业务链路里刷屏（例如 Gate->Scene 的 ReportGCMsg）
    private final ConcurrentHashMap<String, AtomicLong> lastWarnAtMs = new ConcurrentHashMap<>();

    private boolean shouldWarn(String key, long intervalMs) {
        long now = System.currentTimeMillis();
        AtomicLong last = lastWarnAtMs.computeIfAbsent(key, k -> new AtomicLong(0L));
        long prev = last.get();
        return (now - prev) >= intervalMs && last.compareAndSet(prev, now);
    }

    public void sendMsg(ServerType serverType, int msgId, Object msg) {
        trySendMsg(serverType, msgId, msg);
    }

    /**
     * Try sending a message and return whether it was actually sent.
     *
     * <p>IMPORTANT: This method is designed to be non-blocking.
     * Connection establishment is handled by Nacos subscription callbacks + background reconnect/heartbeat.
     * Do NOT block a hot path (e.g. per-player session thread) waiting for connections.</p>
     */
    public boolean trySendMsg(ServerType serverType, int msgId, Object msg) {
        Channel channel = getConnection(serverType);
        if (channel == null || !channel.isActive()) {
            // 1) 配置未就绪：通常是 Nacos 还没回调到 tcpReady 实例（all-in-one 启动期很常见）
            if (!hasServerConfig(serverType)) {
                if (shouldWarn("noConfig:" + serverType.name(), 5000)) {
                    log.warn("Cannot send message {} to server {}: no server config yet (waiting for Nacos tcpReady instance)",
                            msgId, serverType.getName());
                }
                return false;
            }

            // 2) 已有配置但暂未建立连接：由连接状态机驱动重连/退避
            if (shouldWarn("noConn:" + serverType.name(), 2000)) {
                ConnectionFsm fsm = fsms.get(serverType);
                ConnectionState state = fsm != null ? fsm.getState() : ConnectionState.UNCONFIGURED;
                log.warn("Cannot send message {} to server {}: no active connection (state={})",
                        msgId, serverType.getName(), state);
            }
            return false;
        }

        try {
            NetUtils.sendServerMessage(channel, msgId, msg);
            return true;
        } catch (Exception e) {
            // 发送异常通常更值得关注，但也避免刷屏
            if (shouldWarn("sendFail:" + serverType.name(), 1000)) {
                log.error("Failed to send message {} to server {}", msgId, serverType.getName(), e);
            }
            return false;
        }
    }

    public boolean hasServerConfig(ServerType serverType) {
        return serverConfigs.containsKey(serverType);
    }

    public boolean hasActiveConnection(ServerType serverType) {
        ConnectionPool pool = connectionPools.get(serverType);
        if (pool == null) {
            return false;
        }
        Channel channel = pool.getConnection();
        return channel != null && channel.isActive();
    }

    /**
     * Start heartbeat detection
     */

    public void startHeartbeat() {
        if (!heartbeatStarted.compareAndSet(false, true)) {
            return;
        }

        // Ensure single scheduled task
        if (heartbeatTask != null) {
            heartbeatTask.cancel(false);
        }

        heartbeatTask = scheduler.scheduleAtFixedRate(this::heartbeatTick, 5, 30, TimeUnit.SECONDS);

    }

    private void heartbeatTick() {
        for (Map.Entry<ServerType, AtomicBoolean> entry : connectionStatus.entrySet()) {
            ServerType serverType = entry.getKey();
            AtomicBoolean isConnected = entry.getValue();

            if (isConnected.get()) {
                sendHeartbeat(serverType);
            } else {
                ConnectionFsm fsm = fsms.get(serverType);
                if (fsm != null) {
                    driveState(serverType, fsm);
                }
            }
        }
    }




    /**
     * Stop heartbeat detection
     */

    public void stopHeartbeat() {
        if (!heartbeatStarted.getAndSet(false)) {
            return;
        }
        if (heartbeatTask != null) {
            heartbeatTask.cancel(false);
            heartbeatTask = null;
        }
    }

    
    /**
     * Send heartbeat
     * @param serverType Server type
     */
    private void sendHeartbeat(ServerType serverType) {
        Integer requestMsgId = heartbeatRequestMsgIds().get(serverType);
        if (requestMsgId == null) {
            // login / balance 不参与服务器间心跳：发了也没有 handler，只会每 30s 刷一条 ERROR
            return;
        }
        Channel channel = getConnection(serverType);
        if (channel == null || !channel.isActive()) {
            return;
        }
        ServerToServerMessageDecoder.ServerMessage heartbeat = new ServerToServerMessageDecoder.ServerMessage(
                requestMsgId,
                buildHeartbeatPayload(serverType)
        );
        channel.writeAndFlush(heartbeat);
        log.debug("Sent heartbeat ping to {} server (msgId={})", serverType.getName(), requestMsgId);
    }

    private byte[] buildHeartbeatPayload(ServerType serverType) {
        long now = System.currentTimeMillis();
        if (ROLE_SCENE.equals(roleName) && serverType == ServerType.CENTRAL_SERVER) {
            // C++ SSWorkThreadMgr::CheckCSConnect：SSToCS::AskPing
            return SSToCS.AskPing.newBuilder()
                .setMgsid(SSToCS.MsgID.eMsgToCSFromSS_AskPing)
                .setTime(now)
                .build()
                .toByteArray();
        }
        if (serverType == ServerType.SCENE_SERVER) {
            return GSToSS.AskPing.newBuilder()
                .setMgsid(GSToSS.MsgID.eMsgToSSFromGS_AskPing)
                .setTime(now)
                .build()
                .toByteArray();
        }
        return GSToCS.Asking.newBuilder()
            .setMgsid(GSToCS.MsgID.eMsgToCSFromGS_AskPing)
            .setTime(now)
            .build()
            .toByteArray();
    }

    
    private void handleServerMessage(ChannelHandlerContext ctx, ServerType serverType, ServerToServerMessageDecoder.ServerMessage serverMessage) {
        int messageId = serverMessage.getMessageId();
        if (messageId == heartbeatResponseMsgId(serverType)) {
            handleHeartbeatResponse(serverType, serverMessage.getData());
        } else if (messageId == HEARTBEAT_REQUEST_MSG_ID) {
            handleHeartbeatRequest(ctx, serverMessage.getData());
        } else {
            // 对于非心跳消息，记录并传递给消息处理器
            log.info("Received server message {} from {} server", messageId, serverType.getName());
            
            routeServerMessage(serverType, messageId, serverMessage.getData(), ctx);
        }
    }
    
    private void handleHeartbeatResponse(ServerType serverType, byte[] data) {
        try {
            // 24577 同时是 CSToGS.AskPing(CS->GS) 与 SSToGS.AskPingRet(SS->GS)，按来源选类型解析
            long remoteTime;
            if (ROLE_SCENE.equals(roleName) && serverType == ServerType.CENTRAL_SERVER) {
                // C++ SceneServer 侧只记录往返耗时（BattleLogicThreadActor.cpp:39-43）
                CSToSS.PingRet pong = CSToSS.PingRet.parseFrom(data);
                remoteTime = pong.hasTime() ? pong.getTime() : -1L;
            } else if (serverType == ServerType.SCENE_SERVER) {
                SSToGS.AskPingRet pong = SSToGS.AskPingRet.parseFrom(data);
                remoteTime = pong.hasTime() ? pong.getTime() : -1L;
            } else {
                CSToGS.AskPing pong = CSToGS.AskPing.parseFrom(data);
                remoteTime = pong.hasTime() ? pong.getTime() : -1L;
            }
            AtomicBoolean status = connectionStatus.get(serverType);
            if (status != null) {
                status.set(true);
            }
            log.debug("Received heartbeat pong from {} server (time={})", serverType.getName(), remoteTime);
        } catch (InvalidProtocolBufferException e) {
            log.error("Failed to parse heartbeat response from {} server", serverType.getName(), e);
        }
    }

    
    private void handleHeartbeatRequest(ChannelHandlerContext ctx, byte[] data) {
        try {
            GSToCS.Asking ping = GSToCS.Asking.parseFrom(data);
            CSToGS.AskPing pong = CSToGS.AskPing.newBuilder()
                .setMgsid(CSToGS.MsgID.eMsgToGSFromCS_AskPingRet)
                .setTime(System.currentTimeMillis())
                .build();
            ctx.writeAndFlush(new ServerToServerMessageDecoder.ServerMessage(
                HEARTBEAT_RESPONSE_MSG_ID,
                pong.toByteArray()
            ));
            log.debug("Responded heartbeat ping from {} (remoteTime={})", ctx.channel().remoteAddress(), ping.hasTime() ? ping.getTime() : 0L);
        } catch (InvalidProtocolBufferException e) {
            log.error("Failed to parse heartbeat ping from {}", ctx.channel().remoteAddress(), e);
        }
    }





    /**
     * Handle disconnection
     * @param serverType Server type
     * @param channel Connection channel
     */
    public void handleDisconnection(ServerType serverType, Channel channel) {
        ConnectionPool pool = connectionPools.get(serverType);
        if (pool != null) {
            pool.removeConnection(channel);
        }
        
        // If no active connections, update status
        if (pool != null && pool.getActiveConnections() == 0) {
            AtomicBoolean status = connectionStatus.get(serverType);
            if (status != null) {
                status.set(false);
            }

            ConnectionFsm fsm = fsms.get(serverType);
            ServerConfig config = serverConfigs.get(serverType);
            if (fsm != null && config != null) {
                fsm.config = config;
                int failures = Math.max(1, fsm.failures.incrementAndGet());
                transition(serverType, fsm, ConnectionState.BACKOFF, "disconnected");
                long delayMs = computeBackoffMs(config, failures);
                scheduleDrive(serverType, fsm, delayMs, "disconnectedBackoff");
            }
        }
    }
    
    /**
     * Check server connection status
     * @param serverType Server type
     * @return Whether connected
     */
    public boolean isConnected(ServerType serverType) {
        AtomicBoolean status = connectionStatus.get(serverType);
        return status != null && status.get();
    }
    
    /**
     * 以本地服务器身份注册服务器间消息处理器。
     *
     * @param self   本服务器的身份（GATE_SERVER / SCENE_SERVER ...）。同一身份重复注册视为幂等替换，
     *               避免 all-in-one 下同一服务器被多次初始化时产生伪“多归属”冲突。
     * @param handler 该服务器的处理器
     */
    public void registerServerMessageHandler(ServerType self, ServerMessageHandler handler) {
        if (self == null || handler == null) {
            log.warn("Ignored invalid server message handler registration (self={}, handler={})", self, handler);
            return;
        }
        serverMessageHandlers.put(self, handler);
        log.info("Server message handler registered for local server: {} -> {} (total={})",
                self.getName(), handler.getClass().getName(), serverMessageHandlers.size());
    }

    /**
     * 已注册的服务器间消息处理器数量（测试/自检用）
     */
    public int getServerMessageHandlerCount() {
        return serverMessageHandlers.size();
    }

    /**
     * 按 (发送方 namespace, msgId) 归属路由一条服务器间消息。
     *
     * 与客户端消息分发同一思路：归属由各服务器自己的 {@link com.gzc.just.play.last.war.common.handler.MessageHandlerManager} 注册表判定，
     * 而不是按注册顺序猜。唯一归属者消费；无归属或多归属均记 ERROR 且不投递——
     * 宁可显式报错，也不静默投给“看起来像”的那一个。
     */
    void routeServerMessage(ServerType sourceType, int messageId, byte[] messageData,
                            ChannelHandlerContext ctx) {
        if (serverMessageHandlers.isEmpty()) {
            log.debug("No server message handler configured, ignoring message {}", messageId);
            return;
        }

        List<ServerType> owners = new ArrayList<>();
        serverMessageHandlers.forEach((self, handler) -> {
            if (handler.owns(sourceType, messageId)) {
                owners.add(self);
            }
        });

        if (owners.isEmpty()) {
            log.error("No server owns message {} (source: {}), dropped. Registered servers: {}",
                    messageId, sourceType.getName(), serverMessageHandlers.keySet());
            return;
        }
        if (owners.size() > 1) {
            log.error("Message {} (source: {}) is owned by multiple servers {}, dropped to avoid misrouting",
                    messageId, sourceType.getName(), owners);
            return;
        }

        ServerType owner = owners.get(0);
        log.debug("Routing server message {} (source: {}) to {} server", messageId, sourceType.getName(), owner.getName());
        serverMessageHandlers.get(owner).handle(sourceType, messageId, messageData, ctx);
    }
    
    /**
     * Get connection status
     * @return Server connection status map
     */
    public Map<ServerType, Boolean> getConnectionStatus() {
        Map<ServerType, Boolean> status = new ConcurrentHashMap<>();
        connectionStatus.forEach((serverType, atomicBoolean) -> 
            status.put(serverType, atomicBoolean.get()));
        return status;
    }
    
    /**
     * Close all connections
     */
    public void shutdown() {
        log.info("Shutting down server connection manager (role={})...", roleName);

        // Stop scheduled tasks
        stopHeartbeat();
        scheduler.shutdownNow();



        // Cancel per-server scheduled retries
        fsms.forEach((serverType, fsm) -> cancelScheduled(fsm));

        // Close all connections
        connectionPools.values().forEach(ConnectionPool::closeAll);

        // Close Netty event loop group
        // 共享组不归本实例关（由 SharedServerConnectionEventLoopGroup 自己关）
        if (ownsWorkerGroup) {
            workerGroup.shutdownGracefully();
        }
        log.info("Server connection manager shutdown completed (role={})", roleName);
    }
    

    /**
     * Server connection handler
     */
    private class ServerConnectionHandler extends SimpleChannelInboundHandler<Object> {
        private final ServerType serverType;
        
        public ServerConnectionHandler(ServerType serverType) {
            this.serverType = serverType;
        }
        
        @Override
        public void channelActive(ChannelHandlerContext ctx) {
            log.debug("Connection to {} server activated: {}", 
                     serverType.getName(), ctx.channel().remoteAddress());
        }
        
        @Override
        public void channelInactive(ChannelHandlerContext ctx) {
            log.debug("Connection to {} server inactive: {}", 
                     serverType.getName(), ctx.channel().remoteAddress());
            handleDisconnection(serverType, ctx.channel());
        }
        
        @Override
        protected void channelRead0(ChannelHandlerContext ctx, Object msg) {
            if (msg instanceof ServerToServerMessageDecoder.ServerMessage serverMessage) {
                handleServerMessage(ctx, serverType, serverMessage);
                return;
            }
            log.debug("Ignoring unsupported message {} from {} server", 
                      msg == null ? "null" : msg.getClass().getName(), serverType.getName());
        }

        
        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            log.error("Exception in connection to {} server", serverType.getName(), cause);
            ctx.close();
        }
    }
    
    /**
     * Establish connection to a server
     * @param serverType Server type
     * @return CompletableFuture<Channel>
     */
    public CompletableFuture<Channel> establishConnection(ServerType serverType) {
        return connectToServer(serverType);
    }
    
    /**
     * Shutdown all connections
     */
    public void shutdownAll() {
        shutdown();
    }
    
    /**
     * Extension: closeAll method for ConnectionPool
     */
    public static class ConnectionPoolExt {
        public static void closeAll(ConnectionPool pool) {
            Channel channel;
            while ((channel = pool.getConnection()) != null) {
                channel.close();
            }
        }
    }
    
    /**
     * Remove client connection by channel ID
     * @param channelId Channel ID
     */
    public void removeClientConnection(String channelId) {
        // Remove from client connection tracking (if implemented)
        log.debug("Removing client connection: {}", channelId);
    }
    
    /**
     * Register with central server
     * @param serverType Server type
     * @param host Host address
     * @param port Port number
     */
    public void registerWithCentralServer(Enum<?> serverType, String host, int port) {
        log.info("Registering {} with central server at {}:{}", serverType, host, port);
        // Implementation for registering with central server
    }
    
    /**
     * Unregister from central server
     * @param serverType Server type
     */
    public void unregisterFromCentralServer(Enum<?> serverType) {
        log.info("Unregistering {} from central server", serverType);
        // Implementation for unregistering from central server
    }
}