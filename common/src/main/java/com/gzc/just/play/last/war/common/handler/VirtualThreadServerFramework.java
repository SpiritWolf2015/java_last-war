package com.gzc.just.play.last.war.common.handler;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.LongConsumer;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalActorRuntime;
import com.gzc.just.play.last.war.common.actor.ProcessStateChannel;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.layer.tcpsession.TcpSessionController;
import com.gzc.just.play.last.war.common.scanner.MessageDeserializerScanner;

/**
 * 虚拟线程服务器框架
 * 提供统一的虚拟线程处理框架，可用于各种服务器（login-server, balance-server, central-server, scene-server）
 * 采用统一的接口和模式，简化服务器开发
 *
 * <p>注意：这个类不应该作为 Spring Bean，而是由各个 NettyServer 手动创建实例。
 * 会话表、活跃连接表与会话 ID 序列由唯一 owner 命令通道串行读写：Netty 连接建立 /
 * 关闭 / 入站 I/O 线程与关闭线程只投递具名命令，同步返回值按 D3 经窄回调发布。
 */
public class VirtualThreadServerFramework implements TcpSessionController, ServerFrameworkStateSink {
    private static final Logger LOGGER = LoggerFactory.getLogger(VirtualThreadServerFramework.class);

    /** 唯一的框架状态 owner 命令通道。 */
    private final ProcessStateChannel stateChannel = new ProcessGlobalActorRuntime("server-framework-state");

    // 会话管理器，仅在 owner 线程内读写
    private final Map<Long, ServerSession> serverSessions = new HashMap<>();

    // 活跃连接上下文，仅在 owner 线程内读写
    private final Map<Long, ChannelHandlerContext> activeConnections = new HashMap<>();

    private long sessionIdGenerator = 1000;

    // 消息处理器管理器
    private final InboundHandlerRegistry handlerManager;

    // 服务器类型
    private final FrameworkServerType serverType;

    /** 该监听端口固定的入站发送方（对齐 C++ 的 SSPort / GSPort），null 表示不固定 */
    private final com.gzc.just.play.last.war.common.annotation.MessagePeer fixedInboundPeer;

    /** 反序列化器只读注册表，由启动壳在构造期传入。 */
    private final MessageDeserializerScanner deserializerScanner;

    /**
     * 构造函数
     * @param serverType 服务器类型
     * @param deserializerScanner 反序列化器只读注册表
     */
    public VirtualThreadServerFramework(FrameworkServerType serverType,
        MessageDeserializerScanner deserializerScanner) {
        this(serverType, null, deserializerScanner);
    }

    /**
     * @param serverType 服务器类型
     * @param fixedInboundPeer 监听端口固定的入站发送方；null 表示不固定，
     *        仍按“连接登记 > 候选列表”判定
     * @param deserializerScanner 反序列化器只读注册表
     */
    public VirtualThreadServerFramework(FrameworkServerType serverType,
        com.gzc.just.play.last.war.common.annotation.MessagePeer fixedInboundPeer,
        MessageDeserializerScanner deserializerScanner) {
        this.serverType = serverType;
        this.fixedInboundPeer = fixedInboundPeer;
        this.deserializerScanner = Objects.requireNonNull(deserializerScanner, "deserializerScanner");
        this.handlerManager = new MessageHandlerManager(serverType);
        stateChannel.start();

        LOGGER.info("Initialized VirtualThreadServerFramework for {} (fixedInboundPeer={})",
            serverType.getName(), fixedInboundPeer);
    }

    public com.gzc.just.play.last.war.common.annotation.MessagePeer getFixedInboundPeer() {
        return fixedInboundPeer;
    }

    /**
     * 注册消息处理器
     * @param handler 消息处理器
     */
    public void registerHandler(SimpleMessageHandler handler) {
        handlerManager.registerHandler(handler);
        LOGGER.info("Registered message handler: {} for server: {}",
            handler.getName(), serverType.getName());
    }

    /**
     * 为连接创建并启动一个专用的虚拟线程会话，会话 ID 经回调发布。
     * @param ctx Netty通道上下文
     * @param observer 会话 ID 回调
     */
    public void startSession(ChannelHandlerContext ctx, LongConsumer observer) {
        // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：Netty 连接线程 → 框架状态 owner 线程
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new StartSessionCommand(this, ctx, observer));
    }

    @Override
    public long startSessionInOwnerThread(ChannelHandlerContext ctx) {
        // 生成会话ID
        long sessionId = ++sessionIdGenerator;

        // 如果已存在该会话，先停止它
        stopSessionInOwnerThread(sessionId);

        // 创建并启动新的会话
        ServerSession session = new ServerSession(sessionId, ctx, serverType, handlerManager, fixedInboundPeer,
            deserializerScanner);
        session.start();

        serverSessions.put(sessionId, session);

        LOGGER.debug("Started virtual thread session: {} for server: {}", sessionId, serverType.getName());

        return sessionId;
    }

    /**
     * 停止会话，只投递具名命令。
     * @param sessionId 会话ID
     */
    public void stopSession(long sessionId) {
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, new StopSessionCommand(this, sessionId));
    }

    @Override
    public void stopSessionInOwnerThread(long sessionId) {
        ServerSession session = serverSessions.get(sessionId);
        if (session != null) {
            session.stop();
            serverSessions.remove(sessionId);
            activeConnections.remove(sessionId);

            LOGGER.debug("Stopped virtual thread session: {} for server: {}", sessionId, serverType.getName());
        }
    }

    /**
     * 登记活跃连接上下文，只投递具名命令。
     * @param sessionId 会话ID
     * @param ctx Netty通道上下文
     */
    public void registerConnection(long sessionId, ChannelHandlerContext ctx) {
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new RegisterConnectionCommand(this, sessionId, ctx));
    }

    @Override
    public void registerConnectionInOwnerThread(long sessionId, ChannelHandlerContext ctx) {
        activeConnections.put(sessionId, ctx);
    }

    /**
     * 向会话提交消息，返回命令是否成功入队（SHALL NOT 同步读取 owner 线程状态）。
     * @param sessionId 会话ID
     * @param messageId 消息ID
     * @param messageBytes 消息字节数组
     * @return 命令成功投递返回 true
     */
    public boolean submitMessage(long sessionId, int messageId, byte[] messageBytes) {
        return stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new SubmitSessionMessageCommand(this, sessionId, messageId, messageBytes));
    }

    @Override
    public boolean submitMessageInOwnerThread(long sessionId, int messageId, byte[] messageBytes) {
        ServerSession session = serverSessions.get(sessionId);
        if (session == null) {
            LOGGER.warn("Session {} not found for server: {}, ignoring message: {}",
                sessionId, serverType.getName(), messageId);
            return false;
        }

        return session.submitMessage(messageId, messageBytes);
    }

    /**
     * 停止所有会话。
     */
    public void stopAllSessions() {
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, new StopAllSessionsCommand(this));
    }

    @Override
    public void stopAllSessionsInOwnerThread() {
        List<Long> sessionIds = new ArrayList<>(serverSessions.keySet());
        for (Long sessionId : sessionIds) {
            stopSessionInOwnerThread(sessionId);
        }

        LOGGER.info("Stopped all sessions for server: {}", serverType.getName());
    }

    /**
     * 查询当前活跃会话数量。
     * @param observer 数量回调
     */
    public void queryActiveSessionCount(IntConsumer observer) {
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new ActiveCountQueryCommand(this, false, observer));
    }

    /**
     * 查询当前活跃连接数量。
     * @param observer 数量回调
     */
    public void queryActiveConnectionCount(IntConsumer observer) {
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new ActiveCountQueryCommand(this, true, observer));
    }

    /**
     * 查询指定会话是否活跃。
     * @param sessionId 会话ID
     * @param observer 活跃状态回调
     */
    public void querySessionActive(long sessionId, Consumer<Boolean> observer) {
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new SessionActiveQueryCommand(this, sessionId, observer));
    }

    @Override
    public int activeSessionCountInOwnerThread() {
        return serverSessions.size();
    }

    @Override
    public int activeConnectionCountInOwnerThread() {
        return activeConnections.size();
    }

    @Override
    public boolean isSessionActiveInOwnerThread(long sessionId) {
        return serverSessions.containsKey(sessionId);
    }

    /**
     * 查询指定会话的连接上下文。
     * @param sessionId 会话ID
     * @param observer 连接上下文回调
     */
    public void queryClientConnection(long sessionId, Consumer<ChannelHandlerContext> observer) {
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new ConnectionQueryCommand(this, sessionId, observer));
    }

    /**
     * 查询全部活跃连接快照。
     * @param observer 连接表快照回调
     */
    public void queryActiveConnections(Consumer<Map<Long, ChannelHandlerContext>> observer) {
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new ConnectionsQueryCommand(this, observer));
    }

    @Override
    public ChannelHandlerContext connectionInOwnerThread(long sessionId) {
        return activeConnections.get(sessionId);
    }

    @Override
    public Map<Long, ChannelHandlerContext> connectionSnapshotInOwnerThread() {
        return Map.copyOf(activeConnections);
    }

    /**
     * 获取服务器类型
     */
    public FrameworkServerType getServerType() {
        return serverType;
    }

    /**
     * 获取消息处理器管理器
     */
    public MessageHandlerManager getHandlerManager() {
        // 该字段由本类构造且恒为 MessageHandlerManager，向下转型只为保持对外返回类型不变。
        return (MessageHandlerManager) handlerManager;
    }

    /**
     * 初始化框架
     */
    public void init() {
        LOGGER.info("Initializing VirtualThreadServerFramework for {}", serverType.getName());
    }

    /**
     * 处理消息
     * @param messageId 消息ID
     * @param messageData 消息数据
     * @param ctx Netty通道上下文
     */
    public void processMessage(int messageId, byte[] messageData, ChannelHandlerContext ctx) {
        try {
            // 通过消息处理器管理器处理消息
            handlerManager.processMessage(messageId, messageData, ctx);
        } catch (Exception e) {
            LOGGER.error("Error processing message: {}", messageId, e);
        }
    }

    /**
     * 关闭框架
     */
    public void shutdown() {
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, new ShutdownFrameworkCommand(this));
        stateChannel.shutdown();
    }

    @Override
    public void shutdownInOwnerThread() {
        for (ServerSession session : serverSessions.values()) {
            try {
                session.stop();
            } catch (Exception e) {
                LOGGER.error("Error stopping session", e);
            }
        }

        serverSessions.clear();
        activeConnections.clear();

        LOGGER.info("Shutdown VirtualThreadServerFramework for {}", serverType.getName());
    }
}
