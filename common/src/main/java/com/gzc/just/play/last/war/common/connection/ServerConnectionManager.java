package com.gzc.just.play.last.war.common.connection;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import javax.inject.Inject;

import com.google.protobuf.InvalidProtocolBufferException;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.nio.NioSocketChannel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalActorRuntime;
import com.gzc.just.play.last.war.common.actor.ProcessStateChannel;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.common.thread.VirtualExecutors;
import com.gzc.just.play.last.war.protobuf.cs.cstogs.CSToGS;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.protobuf.gs.gstocs.GSToCS;
import com.gzc.just.play.last.war.protobuf.gs.gstoss.GSToSS;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;
import com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS;

/**
 * 服务器间连接管理器：负责管理服务器之间的 TCP 连接，提供连接池、心跳检测与断线重连功能。
 *
 * 一个实例只服务**一个本地服务器角色**。all-in-one 下若多个角色共用同一份实例，
 * 连接池（按远端 ConnectionServerType 聚合）会让 gate 与 scene 复用同一条到 central 的连接，
 * 于是「这条连接属于谁」无从表达（连带导致心跳目标、消息处理器归属都要打补丁）。
 * 现在由各服务器模块的显式工厂产出带名字的实例，经装配入口按角色注入。
 *
 * 资源约束：{@code NioEventLoopGroup} 默认是 {@code 2 × CPU} 线程，多实例会成倍膨胀；
 * 因此构造时优先复用进程级共享组 {@link SharedServerConnectionEventLoopGroup}，
 * 拿不到共享组时才自建，且自建固定 1 个线程。共享组不由本实例关闭。
 *
 * <p>连接池、配置表、状态机、回调表、限频表与心跳调度状态由唯一
 * {@code vt-<role>-conn-state-} 命令通道串行读写：Nacos 订阅回调 / Netty 连接回调 /
 * 心跳调度线程 / 业务消息线程只投递具名命令；装配期写入的服务器间消息处理器表按 D2
 * 保持普通 HashMap、运行期只读。同步返回值按 D3 经窄回调发布，结果动作经进程级
 * 窄接口以具名命令回投原 owner actor，SHALL NOT 在连接状态 owner 线程就地写业务状态。
 */
public class ServerConnectionManager implements ProcessService, ServerConnectionStateSink {

    /**
     * 服务器间消息处理器表：本地服务器身份 -> 处理器。
     *
     * all-in-one 下所有服务器位于同一进程，因而共用一个 ServerConnectionManager，
     * 到 CentralServer 的物理连接也只有一条：GateServer 的 CSToGS 登录/配置回包与
     * SceneServer 的 CSToSS 配置下发会走同一条连接抵达，入站时无法按 channel 区分归属。
     *
     * 因此路由方式与客户端消息分发保持一致：以 (发送方 namespace, msgId) 为键，
     * 询问每个已注册的本地服务器“你有没有这个 handler”，唯一归属者消费；
     * 0 个归属 -> ERROR 丢弃；多个归属 -> ERROR 拒绝投递（不静默挑一个，避免误投）。
     * 本表仅在装配期写入，运行期只读（D2）。
     */
    private final Map<ConnectionServerType, ServerMessageHandler> serverMessageHandlers = new HashMap<>();

    private static final Logger LOGGER = LoggerFactory.getLogger(ServerConnectionManager.class);

    /**
     * GateServer 角色的心跳请求表：对齐 C++ 的 CheckCSConnect / CheckSSConnect——
     * CENTRAL_SERVER 发 {@code GSToCS.Asking}(8193)、SCENE_SERVER 发 {@code GSToSS.AskPing}(16385)。
     * LoginServer / BalanceServer 不在表内，即不发心跳（C++ 中二者既没有 CheckCSConnect
     * 也没有 CheckSSConnect，Gate 到 Balance 只有 GSToBS::ReportAllClientInf 负载上报）。
     */
    private static final Map<ConnectionServerType, Integer> GATE_HEARTBEAT_REQUEST_MSG_IDS = Map.of(
        ConnectionServerType.CENTRAL_SERVER, GSToCS.MsgID.eMsgToCSFromGS_AskPing_VALUE,   // 8193
        ConnectionServerType.SCENE_SERVER, GSToSS.MsgID.eMsgToSSFromGS_AskPing_VALUE      // 16385
    );

    /**
     * SceneServer 角色的心跳请求表：对齐 C++ `SSWorkThreadMgr::CheckCSConnect()`（SSWorkThreadMgr.cpp:249-253），
     * 只向 CentralServer 发 {@code SSToCS.AskPing}(8193)，回包是 {@code CSToSS.PingRet}(16385)。
     */
    private static final Map<ConnectionServerType, Integer> SCENE_HEARTBEAT_REQUEST_MSG_IDS = Map.of(
        ConnectionServerType.CENTRAL_SERVER, SSToCS.MsgID.eMsgToCSFromSS_AskPing_VALUE    // 8193
    );

    /**
     * 心跳请求表按本实例的角色选取：scene 走 SS→CS，其余（gate）走 GS→CS / GS→SS。
     *
     * CentralServer 在 C++ 中不主动发起心跳（只有 GS / SS 会 ping 它），因此 central 角色返回空表。
     */
    private Map<ConnectionServerType, Integer> heartbeatRequestMsgIds() {
        if (ServerConnectionConsts.ROLE_SCENE.equals(roleName)) {
            return SCENE_HEARTBEAT_REQUEST_MSG_IDS;
        }
        if (ServerConnectionConsts.ROLE_CENTRAL.equals(roleName)) {
            return Map.of();
        }
        return GATE_HEARTBEAT_REQUEST_MSG_IDS;
    }

    /**
     * 心跳回包 msgId 按“本角色 + 对端”选取：
     * scene←central 是 {@code CSToSS.PingRet}(16385)，其余都是 24577
     * （{@code CSToGS.AskPing} 或 {@code SSToGS.AskPingRet}）。
     */
    private int heartbeatResponseMsgId(ConnectionServerType serverType) {
        if (ServerConnectionConsts.ROLE_SCENE.equals(roleName) && serverType == ConnectionServerType.CENTRAL_SERVER) {
            return CSToSS.MsgId.eMsgToSSFromCS_AskPingRet_VALUE;   // 16385
        }
        return ServerConnectionConsts.HEARTBEAT_RESPONSE_MSG_ID;                          // 24577
    }

    /** 唯一的连接状态 owner 命令通道。 */
    private final ProcessStateChannel stateChannel;

    // 连接池管理，仅在 owner 线程内读写
    private final Map<ConnectionServerType, ConnectionPool> connectionPools = new HashMap<>();

    // 心跳/退避调度（使用虚拟线程调度器，不占用专用平台线程）
    /** 本实例归属的服务器角色（gate / scene / central），用于日志与线程命名 */
    private final String roleName;

    /** 自建的才关闭；复用共享组时不关 */
    private final boolean ownsWorkerGroup;

    private final ScheduledExecutorService scheduler;

    private boolean heartbeatStarted;

    /** 心跳任务句柄，仅在 owner 线程内读写。 */
    private ScheduledFuture<?> heartbeatTask;

    // 连接状态监控
    private final Map<ConnectionServerType, Boolean> connectionStatus = new HashMap<>();

    // 服务器连接配置
    private final Map<ConnectionServerType, ServerConfig> serverConfigs = new HashMap<>();

    // 每个对端服务器一个连接状态机
    private final Map<ConnectionServerType, ConnectionFsm> fsms = new HashMap<>();

    // 每个对端服务器的 onConnected 回调（例如 Gate->Scene 的 AskRegiste）
    private final Map<ConnectionServerType, List<Consumer<Channel>>> onConnectedCallbacks = new HashMap<>();

    // 限频：避免在高频业务链路里刷屏（例如 Gate->Scene 的 ReportGCMsg）
    private final Map<String, Long> lastWarnAtMs = new HashMap<>();

    // Netty event loop group（共享组，或自建的单线程组）
    private final EventLoopGroup workerGroup;

    public ServerConnectionManager() {
        this("default", null);
    }

    /**
     * @param roleName          服务器角色名（gate / scene / central）
     * @param sharedWorkerGroup 进程级共享事件循环组；为 null 时自建单线程组
     */
    @Inject
    public ServerConnectionManager(String roleName, EventLoopGroup sharedWorkerGroup) {
        this.roleName = (roleName == null || roleName.isBlank()) ? "default" : roleName;
        this.ownsWorkerGroup = sharedWorkerGroup == null;
        // 自建时固定 1 线程：连接上只有 30s 一次心跳 + 少量业务包，默认 2×CPU 太浪费
        this.workerGroup = ownsWorkerGroup ? new NioEventLoopGroup(1) : sharedWorkerGroup;
        this.scheduler = VirtualExecutors.newVirtualScheduledExecutor(this.roleName + "-server-conn-scheduler");
        this.stateChannel = new ProcessGlobalActorRuntime(this.roleName + "-conn-state");
        stateChannel.start();
    }

    public String getRoleName() {
        return roleName;
    }

    /** 显式关闭时释放连接与调度器（共享组由持有它的类关闭），由装配入口 {@code close()} 调用。 */
    public void destroy() {
        shutdown();
    }

    /**
     * 注册服务器连接配置
     * @param serverType 服务器类型
     * @param config 服务器连接配置
     */
    public void registerServerConfig(ConnectionServerType serverType, ServerConfig config) {
        registerServerConfig(serverType, config, null);
    }

    /**
     * 注册服务器连接配置，并可选择性地附加 onConnected 回调。
     *
     * <p>只投递具名命令，命令体在 owner 线程内驱动状态机。</p>
     */
    public void registerServerConfig(ConnectionServerType serverType, ServerConfig config,
        Consumer<Channel> onConnected) {
        // @ThreadDispatch(ThreadDispatchRoute.PROCESS_TO_IO)：Nacos 订阅回调线程 → 连接状态 owner 线程
        stateChannel.submit(ThreadDispatchRoute.PROCESS_TO_IO,
            new RegisterServerConfigCommand(this, serverType, config, onConnected));
    }

    @Override
    public void registerConfigInOwnerThread(ConnectionServerType serverType, ServerConfig config,
        Consumer<Channel> onConnected) {
        if (serverType == null || config == null) {
            return;
        }

        // 连接池与状态只在首次注册时初始化
        connectionStatus.putIfAbsent(serverType, Boolean.FALSE);
        connectionPools.putIfAbsent(serverType, new ConnectionPool(10));

        if (onConnected != null) {
            List<Consumer<Channel>> callbacks = onConnectedCallbacks.get(serverType);
            if (callbacks == null) {
                callbacks = new ArrayList<>();
                onConnectedCallbacks.put(serverType, callbacks);
            }
            callbacks.add(onConnected);
        }

        ServerConfig oldConfig = serverConfigs.put(serverType, config);

        ConnectionFsm fsm = fsms.get(serverType);
        if (fsm == null) {
            fsm = new ConnectionFsm();
            fsms.put(serverType, fsm);
        }
        boolean configChanged = oldConfig == null
            || !Objects.equals(oldConfig.getHost(), config.getHost())
            || oldConfig.getPort() != config.getPort();

        fsm.config = config;

        if (configChanged) {
            // 配置变更：关闭旧连接，从 DISCOVERED 重新开始
            ConnectionPool pool = connectionPools.get(serverType);
            if (pool != null) {
                pool.closeAll();
            }
            connectionStatus.put(serverType, Boolean.FALSE);
            transition(serverType, fsm, ConnectionState.DISCOVERED, "configChanged");
        } else {
            // 保持状态不变，但确保至少处于 DISCOVERED
            if (fsm.getState() == ConnectionState.UNCONFIGURED) {
                transition(serverType, fsm, ConnectionState.DISCOVERED, "configured");
            }
        }

        driveStateInOwnerThread(serverType, fsm);
    }

    /**
     * 连接到指定的服务器，仅由 owner 线程调用（发起的是 I/O，不读 owner 状态）。
     * @param serverType 服务器类型
     * @param config 服务器连接配置
     * @return 连接结果 Future
     */
    public CompletableFuture<Channel> connectToServer(ConnectionServerType serverType, ServerConfig config) {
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
            .handler(new ClientChannelInitializer(this, serverType));

        // 发起连接
        bootstrap.connect(config.getHost(), config.getPort())
            .addListener(new ConnectResultListener(this, serverType, config, future));

        return future;
    }

    private void transition(ConnectionServerType serverType, ConnectionFsm fsm,
        ConnectionState newState, String reason) {
        ConnectionState old = fsm.state.getAndSet(newState);
        if (old != newState) {
            LOGGER.info("[CONN_FSM] {} {} -> {} ({})", serverType.getName(), old, newState, reason);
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

    private void scheduleDrive(ConnectionServerType serverType, ConnectionFsm fsm, long delayMs, String reason) {
        cancelScheduled(fsm);
        fsm.scheduled = scheduler.schedule(new DriveStateTask(this, serverType, fsm, reason),
            delayMs, TimeUnit.MILLISECONDS);

    }

    private void fireOnConnected(ConnectionServerType serverType, Channel channel) {
        List<Consumer<Channel>> callbacks = onConnectedCallbacks.get(serverType);
        if (callbacks == null || callbacks.isEmpty()) {
            return;
        }
        for (Consumer<Channel> cb : callbacks) {
            try {
                cb.accept(channel);
            } catch (Exception e) {
                LOGGER.error("[CONN_FSM] onConnected callback failed: serverType={} channel={}", serverType,
                    channel.remoteAddress(), e);
            }
        }
    }

    /** 调度线程只投递具名命令，SHALL NOT 就地读写状态机。 */
    void driveState(ConnectionServerType serverType, ConnectionFsm fsm) {
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new DriveStateCommand(this, serverType, fsm));
    }

    @Override
    public void driveStateInOwnerThread(ConnectionServerType serverType, ConnectionFsm fsm) {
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

        // 由 DISCOVERED / BACKOFF 进入 CONNECTING
        if (!fsm.state.compareAndSet(state, ConnectionState.CONNECTING)) {
            return;
        }
        cancelScheduled(fsm);

        connectToServer(serverType, config)
            .thenAccept(new ConnectSuccessConsumer(this, serverType, fsm))
            .exceptionally(new ConnectFailureFunction(this, serverType, fsm, config));
    }

    /**
     * 取指定服务类型下的全部当前连接（供按实例选路使用），结果经回调发布。
     * @param serverType 目标服务类型
     * @param observer 连接快照回调
     */
    public void queryChannels(ConnectionServerType serverType, Consumer<List<Channel>> observer) {
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new ChannelsQueryCommand(this, serverType, observer));
    }

    @Override
    public List<Channel> channelsInOwnerThread(ConnectionServerType serverType) {
        ConnectionPool pool = connectionPools.get(serverType);
        if (pool == null) {
            return List.of();
        }
        return List.copyOf(pool.getConnections());
    }

    /**
     * 查询指定服务类型下的当前连接。
     * @param serverType 目标服务类型
     * @param observer 连接回调
     */
    public void queryConnection(ConnectionServerType serverType, Consumer<Channel> observer) {
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new ConnectionQueryCommand(this, serverType, observer));
    }

    @Override
    public Channel connectionInOwnerThread(ConnectionServerType serverType) {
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

    private boolean shouldWarn(String key, long intervalMs) {
        long now = System.currentTimeMillis();
        Long last = lastWarnAtMs.get(key);
        if (last == null || (now - last) >= intervalMs) {
            lastWarnAtMs.put(key, now);
            return true;
        }
        return false;
    }

    public void sendMsg(ConnectionServerType serverType, int msgId, Object msg) {
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new SendMsgCommand(this, serverType, msgId, msg, null));
    }

    /**
     * 尝试发送消息，结果按 D3 经窄回调发布。
     *
     * <p>重要：该方法被设计为非阻塞。连接的建立由 Nacos 订阅回调与后台重连/心跳负责，
     * 不要在热路径（例如每个玩家会话所在的线程）上阻塞等待连接。</p>
     *
     * @param serverType 目标服务器类型
     * @param msgId 消息 ID
     * @param msg 消息体
     * @param observer 发送结果回调
     */
    public void trySendMsg(ConnectionServerType serverType, int msgId, Object msg,
        Consumer<Boolean> observer) {
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new SendMsgCommand(this, serverType, msgId, msg, observer));
    }

    @Override
    public boolean trySendMsgInOwnerThread(ConnectionServerType serverType, int msgId, Object msg) {
        Channel channel = connectionInOwnerThread(serverType);
        if (channel == null || !channel.isActive()) {
            // 1) 配置未就绪：通常是 Nacos 还没回调到 tcpReady 实例（all-in-one 启动期很常见）
            if (!serverConfigs.containsKey(serverType)) {
                if (shouldWarn("noConfig:" + serverType.name(), 5000)) {
                    LOGGER.warn(
                        "Cannot send message {} to server {}: no server config yet (waiting for Nacos tcpReady instance)",
                        msgId, serverType.getName());
                }
                return false;
            }

            // 2) 已有配置但暂未建立连接：由连接状态机驱动重连/退避
            if (shouldWarn("noConn:" + serverType.name(), 2000)) {
                ConnectionFsm fsm = fsms.get(serverType);
                ConnectionState state = fsm != null ? fsm.getState() : ConnectionState.UNCONFIGURED;
                LOGGER.warn("Cannot send message {} to server {}: no active connection (state={})",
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
                LOGGER.error("Failed to send message {} to server {}", msgId, serverType.getName(), e);
            }
            return false;
        }
    }

    /** 查询连接配置是否就绪，结果经回调发布。 */
    public void queryServerConfig(ConnectionServerType serverType, Consumer<Boolean> observer) {
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new BooleanStateQueryCommand(this, serverType, 1, observer));
    }

    /** 查询是否已连接，结果经回调发布。 */
    public void queryConnected(ConnectionServerType serverType, Consumer<Boolean> observer) {
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new BooleanStateQueryCommand(this, serverType, 2, observer));
    }

    /** 查询是否存在活跃连接，结果经回调发布。 */
    public void queryActiveConnection(ConnectionServerType serverType, Consumer<Boolean> observer) {
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new BooleanStateQueryCommand(this, serverType, 3, observer));
    }

    /**
     * 启动心跳检测，只投递具名命令。
     */
    public void startHeartbeat() {
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, new StartHeartbeatCommand(this));
    }

    @Override
    public void startHeartbeatInOwnerThread() {
        if (heartbeatStarted) {
            return;
        }
        heartbeatStarted = true;

        // 确保只有一个调度任务
        if (heartbeatTask != null) {
            heartbeatTask.cancel(false);
        }

        heartbeatTask = scheduler.scheduleAtFixedRate(new HeartbeatTickTask(this), 5, 30, TimeUnit.SECONDS);
    }

    /** 调度线程只投递具名命令，SHALL NOT 就地读写连接状态。 */
    void heartbeatTick() {
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, new HeartbeatTickCommand(this));
    }

    @Override
    public void heartbeatTickInOwnerThread() {
        for (Map.Entry<ConnectionServerType, Boolean> entry : connectionStatus.entrySet()) {
            ConnectionServerType serverType = entry.getKey();
            boolean isConnected = entry.getValue();

            if (isConnected) {
                sendHeartbeat(serverType);
            } else {
                ConnectionFsm fsm = fsms.get(serverType);
                if (fsm != null) {
                    driveStateInOwnerThread(serverType, fsm);
                }
            }
        }
    }

    /**
     * 停止心跳检测，只投递具名命令。
     */
    public void stopHeartbeat() {
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, new StopHeartbeatCommand(this));
    }

    @Override
    public void stopHeartbeatInOwnerThread() {
        if (!heartbeatStarted) {
            return;
        }
        heartbeatStarted = false;
        if (heartbeatTask != null) {
            heartbeatTask.cancel(false);
            heartbeatTask = null;
        }
    }

    /**
     * 发送心跳，仅在 owner 线程内执行
     * @param serverType 服务器类型
     */
    private void sendHeartbeat(ConnectionServerType serverType) {
        Integer requestMsgId = heartbeatRequestMsgIds().get(serverType);
        if (requestMsgId == null) {
            // login / balance 不参与服务器间心跳：发了也没有 handler，只会每 30s 刷一条 ERROR
            return;
        }
        Channel channel = connectionInOwnerThread(serverType);
        if (channel == null || !channel.isActive()) {
            return;
        }
        ServerMessage heartbeat = new ServerMessage(
            requestMsgId,
            buildHeartbeatPayload(serverType));
        channel.writeAndFlush(heartbeat);
        LOGGER.debug("Sent heartbeat ping to {} server (msgId={})", serverType.getName(), requestMsgId);
    }

    private byte[] buildHeartbeatPayload(ConnectionServerType serverType) {
        long now = System.currentTimeMillis();
        if (ServerConnectionConsts.ROLE_SCENE.equals(roleName) && serverType == ConnectionServerType.CENTRAL_SERVER) {
            // C++ SSWorkThreadMgr::CheckCSConnect：SSToCS::AskPing
            return SSToCS.AskPing.newBuilder()
                .setMgsid(SSToCS.MsgID.eMsgToCSFromSS_AskPing)
                .setTime(now)
                .build()
                .toByteArray();
        }
        if (serverType == ConnectionServerType.SCENE_SERVER) {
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

    /** Netty 入站线程只投递具名命令，SHALL NOT 就地分发。 */
    void handleServerMessage(ChannelHandlerContext ctx, ConnectionServerType serverType,
        ServerMessage serverMessage) {
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new ServerMessageCommand(this, ctx, serverType, serverMessage));
    }

    @Override
    public void handleServerMessageInOwnerThread(ChannelHandlerContext ctx, ConnectionServerType serverType,
        ServerMessage serverMessage) {
        int messageId = serverMessage.getMessageId();
        if (messageId == heartbeatResponseMsgId(serverType)) {
            handleHeartbeatResponse(serverType, serverMessage.getData());
        } else if (messageId == ServerConnectionConsts.HEARTBEAT_REQUEST_MSG_ID) {
            handleHeartbeatRequest(ctx, serverMessage.getData());
        } else {
            // 对于非心跳消息，记录并传递给消息处理器
            LOGGER.info("Received server message {} from {} server", messageId, serverType.getName());

            routeServerMessage(serverType, messageId, serverMessage.getData(), ctx);
        }
    }

    private void handleHeartbeatResponse(ConnectionServerType serverType, byte[] data) {
        try {
            // 24577 同时是 CSToGS.AskPing(CS->GS) 与 SSToGS.AskPingRet(SS->GS)，按来源选类型解析
            long remoteTime;
            if (ServerConnectionConsts.ROLE_SCENE.equals(roleName)
                && serverType == ConnectionServerType.CENTRAL_SERVER) {
                // C++ SceneServer 侧只记录往返耗时（BattleLogicThreadActor.cpp:39-43）
                CSToSS.PingRet pong = CSToSS.PingRet.parseFrom(data);
                remoteTime = pong.hasTime() ? pong.getTime() : -1L;
            } else if (serverType == ConnectionServerType.SCENE_SERVER) {
                SSToGS.AskPingRet pong = SSToGS.AskPingRet.parseFrom(data);
                remoteTime = pong.hasTime() ? pong.getTime() : -1L;
            } else {
                CSToGS.AskPing pong = CSToGS.AskPing.parseFrom(data);
                remoteTime = pong.hasTime() ? pong.getTime() : -1L;
            }
            connectionStatus.put(serverType, Boolean.TRUE);
            LOGGER.debug("Received heartbeat pong from {} server (time={})", serverType.getName(), remoteTime);
        } catch (InvalidProtocolBufferException e) {
            LOGGER.error("Failed to parse heartbeat response from {} server", serverType.getName(), e);
        }
    }

    private void handleHeartbeatRequest(ChannelHandlerContext ctx, byte[] data) {
        try {
            GSToCS.Asking ping = GSToCS.Asking.parseFrom(data);
            long remoteTime = ping.hasTime() ? ping.getTime() : 0L;
            CSToGS.AskPing pong = CSToGS.AskPing.newBuilder()
                .setMgsid(CSToGS.MsgID.eMsgToGSFromCS_AskPingRet)
                .setTime(remoteTime)
                .build();
            ctx.writeAndFlush(new ServerMessage(
                ServerConnectionConsts.HEARTBEAT_RESPONSE_MSG_ID,
                pong.toByteArray()));
            LOGGER.debug("Responded heartbeat ping from {} (remoteTime={})", ctx.channel().remoteAddress(),
                remoteTime);
        } catch (InvalidProtocolBufferException e) {
            LOGGER.error("Failed to parse heartbeat ping from {}", ctx.channel().remoteAddress(), e);
        }
    }

    /**
     * 处理断连，只投递具名命令
     * @param serverType 服务器类型
     * @param channel 断连的连接 Channel
     */
    public void handleDisconnection(ConnectionServerType serverType, Channel channel) {
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new DisconnectionCommand(this, serverType, channel));
    }

    @Override
    public void handleDisconnectionInOwnerThread(ConnectionServerType serverType, Channel channel) {
        ConnectionPool pool = connectionPools.get(serverType);
        if (pool != null) {
            pool.removeConnection(channel);
        }

        // 若已无活跃连接，则更新连接状态
        if (pool != null && pool.getActiveConnections() == 0) {
            connectionStatus.put(serverType, Boolean.FALSE);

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
     * 以本地服务器身份注册服务器间消息处理器（装配期写入，D2）。
     *
     * @param self   本服务器的身份（GATE_SERVER / SCENE_SERVER ...）。同一身份重复注册视为幂等替换，
     *               避免 all-in-one 下同一服务器被多次初始化时产生伪“多归属”冲突。
     * @param handler 该服务器的处理器
     */
    public void registerServerMessageHandler(ConnectionServerType self, ServerMessageHandler handler) {
        if (self == null || handler == null) {
            LOGGER.warn("Ignored invalid server message handler registration (self={}, handler={})", self, handler);
            return;
        }
        serverMessageHandlers.put(self, handler);
        LOGGER.info("Server message handler registered for local server: {} -> {} (total={})",
            self.getName(), handler.getClass().getName(), serverMessageHandlers.size());
    }

    /**
     * 已注册的服务器间消息处理器数量（测试/自检用）
     */
    public int getServerMessageHandlerCount() {
        return serverMessageHandlers.size();
    }

    /**
     * 按 (发送方 namespace, msgId) 归属路由一条服务器间消息，仅在 owner 线程内执行。
     *
     * 与客户端消息分发同一思路：归属由各服务器自己的 {@link com.gzc.just.play.last.war.common.handler.MessageHandlerManager} 注册表判定，
     * 而不是按注册顺序猜。唯一归属者消费；无归属或多归属均记 ERROR 且不投递——
     * 宁可显式报错，也不静默投给“看起来像”的那一个。
     */
    void routeServerMessage(ConnectionServerType sourceType, int messageId, byte[] messageData,
        ChannelHandlerContext ctx) {
        if (serverMessageHandlers.isEmpty()) {
            LOGGER.debug("No server message handler configured, ignoring message {}", messageId);
            return;
        }

        List<ConnectionServerType> owners = new ArrayList<>();
        for (Map.Entry<ConnectionServerType, ServerMessageHandler> entry : serverMessageHandlers.entrySet()) {
            if (entry.getValue().owns(sourceType, messageId)) {
                owners.add(entry.getKey());
            }
        }

        if (owners.isEmpty()) {
            LOGGER.error("No server owns message {} (source: {}), dropped. Registered servers: {}",
                messageId, sourceType.getName(), serverMessageHandlers.keySet());
            return;
        }
        if (owners.size() > 1) {
            LOGGER.error("Message {} (source: {}) is owned by multiple servers {}, dropped to avoid misrouting",
                messageId, sourceType.getName(), owners);
            return;
        }

        ConnectionServerType owner = owners.get(0);
        LOGGER.debug("Routing server message {} (source: {}) to {} server", messageId, sourceType.getName(),
            owner.getName());
        serverMessageHandlers.get(owner).handle(sourceType, messageId, messageData, ctx);
    }

    /** 查询连接状态，owner 线程内构造不可变快照后经回调发布。 */
    public void queryConnectionStatus(Consumer<Map<ConnectionServerType, Boolean>> observer) {
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, new StatusQueryCommand(this, observer));
    }

    @Override
    public Map<ConnectionServerType, Boolean> statusSnapshotInOwnerThread() {
        return Map.copyOf(connectionStatus);
    }

    @Override
    public boolean booleanStateInOwnerThread(ConnectionServerType serverType, int kind) {
        if (kind == 1) {
            return serverConfigs.containsKey(serverType);
        }
        if (kind == 2) {
            return Boolean.TRUE.equals(connectionStatus.get(serverType));
        }
        return hasActiveConnectionInOwnerThread(serverType);
    }

    private boolean hasActiveConnectionInOwnerThread(ConnectionServerType serverType) {
        ConnectionPool pool = connectionPools.get(serverType);
        if (pool == null) {
            return false;
        }
        Channel channel = pool.getConnection();
        return channel != null && channel.isActive();
    }

    /**
     * 关闭所有连接，只投递具名命令。
     */
    public void shutdown() {
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, new ShutdownConnectionCommand(this));
        stateChannel.shutdown();
    }

    @Override
    public void shutdownInOwnerThread() {
        LOGGER.info("Shutting down server connection manager (role={})...", roleName);

        // 停止调度任务
        stopHeartbeatInOwnerThread();
        scheduler.shutdownNow();

        // 取消每个对端服务器已排期的重试
        for (Map.Entry<ConnectionServerType, ConnectionFsm> entry : fsms.entrySet()) {
            cancelScheduled(entry.getValue());
        }

        // 关闭所有连接
        for (ConnectionPool pool : connectionPools.values()) {
            pool.closeAll();
        }

        // 关闭 Netty EventLoopGroup
        // 共享组不归本实例关（由 SharedServerConnectionEventLoopGroup 自己关）
        if (ownsWorkerGroup) {
            workerGroup.shutdownGracefully();
        }
        LOGGER.info("Server connection manager shutdown completed (role={})", roleName);
    }

    /**
     * 关闭所有连接
     */
    public void shutdownAll() {
        shutdown();
    }

    /**
     * 按 channel ID 移除客户端连接
     * @param channelId 通道 ID
     */
    public void removeClientConnection(String channelId) {
        // 从客户端连接跟踪中移除（若已实现）
        LOGGER.debug("Removing client connection: {}", channelId);
    }

    /**
     * 向 CentralServer 注册
     * @param serverType 服务器类型
     * @param host 主机地址
     * @param port 端口号
     */
    public void registerWithCentralServer(Enum<?> serverType, String host, int port) {
        LOGGER.info("Registering {} with central server at {}:{}", serverType, host, port);
        // 向 CentralServer 注册的具体实现
    }

    /**
     * 从 CentralServer 注销
     * @param serverType 服务器类型
     */
    public void unregisterFromCentralServer(Enum<?> serverType) {
        LOGGER.info("Unregistering {} from central server", serverType);
        // 从 CentralServer 注销的具体实现
    }

    /** 连接结果回调：只投递具名命令，SHALL NOT 就地写连接状态。 */
    void handleConnectResult(ChannelFuture connectFuture, ConnectionServerType serverType,
        ServerConfig config, CompletableFuture<Channel> future) {
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new ConnectResultCommand(this, connectFuture, serverType, config, future));
    }

    @Override
    public void handleConnectResultInOwnerThread(ChannelFuture connectFuture, ConnectionServerType serverType,
        ServerConfig config, CompletableFuture<Channel> future) {
        if (connectFuture.isSuccess()) {
            Channel channel = connectFuture.channel();
            ConnectionPool pool = connectionPools.get(serverType);
            if (pool.addConnection(channel)) {
                connectionStatus.put(serverType, Boolean.TRUE);
                future.complete(channel);
                LOGGER.info("Successfully connected to {} server at {}:{}",
                    serverType.getName(), config.getHost(), config.getPort());
            } else {
                channel.close();
                future.completeExceptionally(new RuntimeException("Connection pool is full"));
            }
        } else {
            connectionStatus.put(serverType, Boolean.FALSE);
            future.completeExceptionally(connectFuture.cause());
            LOGGER.error("Failed to connect to {} server at {}:{}, cause: {}",
                serverType.getName(), config.getHost(), config.getPort(), connectFuture.cause().getMessage());
        }
    }

    /** 连接成功：只投递具名命令。 */
    void onConnectSuccess(ConnectionServerType serverType, ConnectionFsm fsm, Channel channel) {
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new ConnectSuccessCommand(this, serverType, fsm, channel));
    }

    @Override
    public void onConnectSuccessInOwnerThread(ConnectionServerType serverType, ConnectionFsm fsm, Channel channel) {
        fsm.failures.set(0);
        transition(serverType, fsm, ConnectionState.CONNECTED, "connectSuccess");
        fireOnConnected(serverType, channel);
    }

    /** 连接失败：只投递具名命令。 */
    void onConnectFailure(ConnectionServerType serverType, ConnectionFsm fsm, ServerConfig config) {
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new ConnectFailureCommand(this, serverType, fsm, config));
    }

    @Override
    public void onConnectFailureInOwnerThread(ConnectionServerType serverType, ConnectionFsm fsm,
        ServerConfig config) {
        int failures = fsm.failures.incrementAndGet();
        transition(serverType, fsm, ConnectionState.BACKOFF, "connectFail");
        long delayMs = computeBackoffMs(config, failures);
        scheduleDrive(serverType, fsm, delayMs, "backoff");
    }
}
