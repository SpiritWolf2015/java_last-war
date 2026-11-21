package com.gzc.just.play.last.war.gateserver;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import io.netty.channel.ChannelHandlerContext;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;

import com.gzc.just.play.last.war.common.auth.GateTokenService;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.common.handler.MessageHandlerManager;
import com.gzc.just.play.last.war.common.handler.ServerAttributes;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.handler.VirtualThreadNettyServer;
import com.gzc.just.play.last.war.common.handler.VirtualThreadServerFramework;
import com.gzc.just.play.last.war.gateserver.annotation.GcForward;
import com.gzc.just.play.last.war.gateserver.config.GateConnectionManagerConfig;
import com.gzc.just.play.last.war.gateserver.handler.ClientAttributes;

/**
 * Gate Server的Netty服务器实现
 * 使用虚拟线程处理网关服务器请求
 */
public class GateNettyServer extends VirtualThreadNettyServer {
    private static final Logger LOGGER = LoggerFactory.getLogger(GateNettyServer.class);

    @Value("${gate.server.port:40001}")
    private int gateServerPort;

    @Value("${gate.server.host:127.0.0.1}")
    private String gateServerHost;

    @Autowired(required = false)
    private GateTokenService gateTokenService;

    @Autowired
    @Qualifier(GateConnectionManagerConfig.BEAN_NAME)
    private ServerConnectionManager serverConnectionManager;

    public GateNettyServer() {
        LOGGER.info("GateNettyServer bean is being constructed");
    }

    @PostConstruct
    public void init() {
        LOGGER.info("GateNettyServer post-construct initialization");

        // 设置服务器间消息处理
        setupServerMessageHandling();
    }

    @Override
    protected int getNettyPort() {
        return gateServerPort;
    }

    @Override
    protected String getNettyHost() {
        return gateServerHost;
    }

    @Override
    protected VirtualThreadServerFramework.ServerType getServerType() {
        return VirtualThreadServerFramework.ServerType.GATE_SERVER;
    }

    @Override
    protected void initializeHandlers() {
        if (messageHandlerScanner == null) {
            throw new IllegalStateException("MessageHandlerScanner is not available for Gate Server");
        }
        // AskPingSS(16385) 由 GateServer 本地回复（对齐 C++ GSKernel_MainThread_GCMsgHandler.cpp:93），
        // 与其它 handler 一并由显式集合注册，SHALL NOT 再按类型反查容器。
        messageHandlerScanner.registerHandlersForServerType(
            VirtualThreadServerFramework.ServerType.GATE_SERVER, framework);
        // @GcForward 的额外 msgId 映射同样取自该显式集合
        registerGcForwarders();
        LOGGER.info("Initialized {} handlers for Gate Server from explicit registry",
            framework.getHandlerManager().getHandlerCount());

        // 设置服务器间消息处理
        setupServerMessageHandling();
    }

    /**
     * 服务器间连接的消息来源 -> 发送方枚举。
     * 服务器间消息不走 ServerSession，而是由 ServerConnectionManager 回调到这里，
     * 因此必须显式按 sourceType 选择发送方，否则 CSToGS / SSToGS 会共用同一个 msgId 坑位。
     */
    private static com.gzc.just.play.last.war.common.annotation.MessageHandler.MessagePeer toPeer(
        com.gzc.just.play.last.war.common.connection.ServerConnectionManager.ServerType sourceType) {
        if (sourceType == null) {
            return com.gzc.just.play.last.war.common.annotation.MessageHandler.MessagePeer.GS;
        }
        if (sourceType == ServerConnectionManager.ServerType.CENTRAL_SERVER) {
            return com.gzc.just.play.last.war.common.annotation.MessageHandler.MessagePeer.CS;
        }
        if (sourceType == ServerConnectionManager.ServerType.SCENE_SERVER) {
            return com.gzc.just.play.last.war.common.annotation.MessageHandler.MessagePeer.SS;
        }
        if (sourceType == ServerConnectionManager.ServerType.LOGIN_SERVER) {
            return com.gzc.just.play.last.war.common.annotation.MessageHandler.MessagePeer.LS;
        }
        if (sourceType == ServerConnectionManager.ServerType.BALANCE_SERVER) {
            return com.gzc.just.play.last.war.common.annotation.MessageHandler.MessagePeer.BS;
        }
        return com.gzc.just.play.last.war.common.annotation.MessageHandler.MessagePeer.GS;
    }

    /**
     * 设置服务器间消息处理
     */
    private void setupServerMessageHandling() {
        if (serverConnectionManager != null) {
            LOGGER.info("Setting up server message handling for Gate Server");

            // 以本地身份 GATE_SERVER 注册：归属由 GateServer 自己的 (发送方 namespace, msgId)
            // 注册表判定，不依赖注册顺序，也不写死 msgId 白名单。
            ServerConnectionManager.ServerMessageHandler gateHandler = new GateServerMessageHandler(this);
            serverConnectionManager.registerServerMessageHandler(
                ServerConnectionManager.ServerType.GATE_SERVER, gateHandler);
        } else {
            LOGGER.error("ServerConnectionManager is null, cannot set up server message handling");
        }
    }

    /**
     * 判断本 Gate 是否拥有该服务器间消息（对齐原匿名内部类逻辑）。
     *
     * @param sourceType 消息来源服务器类型
     * @param messageId 消息号
     * @return 本地是否存在对应处理器
     */
    boolean ownsServerMessage(ServerConnectionManager.ServerType sourceType, int messageId) {
        MessageHandlerManager manager = framework != null ? framework.getHandlerManager() : null;
        return manager != null && manager.getHandler(messageId, toPeer(sourceType)) != null;
    }

    /**
     * 处理服务器间消息（对齐原匿名内部类逻辑）。
     *
     * @param sourceType 消息来源服务器类型
     * @param messageId 消息号
     * @param messageData 原始负载
     * @param ctx 连接上下文
     */
    void handleServerMessage(ServerConnectionManager.ServerType sourceType, int messageId,
        byte[] messageData, ChannelHandlerContext ctx) {
        LOGGER.debug("Handling server message {} from {} server", messageId, sourceType.getName());
        if (framework != null && framework.getHandlerManager() != null) {
            framework.getHandlerManager().processMessage(messageId, messageData, null, toPeer(sourceType));
        } else {
            LOGGER.error("Framework or HandlerManager is null, cannot process message");
        }
    }

    private void registerGcForwarders() {
        if (framework == null || framework.getHandlerManager() == null) {
            LOGGER.warn("Cannot register GC forwarders: framework is null");
            return;
        }
        Map<String, Object> handlers = messageHandlerScanner.getHandlersForServerType(
            VirtualThreadServerFramework.ServerType.GATE_SERVER);
        for (Map.Entry<String, Object> entry : handlers.entrySet()) {
            String name = entry.getKey();
            Object bean = entry.getValue();
            if (!(bean instanceof SimpleMessageHandler handler)) {
                continue;
            }
            GcForward ann = bean.getClass().getAnnotation(GcForward.class);
            if (ann == null) {
                continue;
            }
            if (ann.msgIds().length == 0) {
                LOGGER.warn("Bean {} missing msgIds on @GcForward", name);
                continue;
            }
            // 默认 msgId 已由显式集合注册，这里只补 @GcForward 声明的额外 msgId 映射
            for (int msgId : ann.msgIds()) {
                framework.getHandlerManager().registerHandler(msgId, handler);
                LOGGER.info("Registered GC forwarder {} for msgId {} -> {}", name, msgId, ann.target().getName());
            }
        }
    }

    @Override
    protected void onConnectionActive(ChannelHandlerContext ctx) {

        super.onConnectionActive(ctx);
        Long sessionId = ctx.channel().attr(ServerAttributes.SESSION_ID).get();
        if (sessionId != null) {
            ctx.channel().attr(ClientAttributes.SESSION_ID).set(sessionId);
            LOGGER.info("New gate connection from: {} (session={})", ctx.channel().remoteAddress(), sessionId);

            // 记录所有活动连接以便调试
            LOGGER.info("Total active connections: {}", activeConnections.size());
        }
    }

    @Override
    protected void onConnectionInactive(ChannelHandlerContext ctx) {
        Long sessionId = ctx.channel().attr(ServerAttributes.SESSION_ID).get();
        if (sessionId != null && gateTokenService != null) {
            gateTokenService.releaseSession(sessionId);
        }
        super.onConnectionInactive(ctx);
        LOGGER.debug("Gate connection closed from: {} (session={})", ctx.channel().remoteAddress(), sessionId);
    }

    /**
     * 获取客户端连接
     */
    public ChannelHandlerContext getClientConnection(long sessionId) {
        return activeConnections.get(sessionId);
    }

    /**
     * 获取所有活动连接（用于调试）
     */
    public ConcurrentHashMap<Long, ChannelHandlerContext> getActiveConnections() {
        return activeConnections;
    }

    /**
     * 记录连接活动（用于调试）
     */
    public void logConnectionActivity() {
        LOGGER.info("=== Connection Activity Report ===");
        LOGGER.info("Total active connections: {}", activeConnections.size());
        for (Map.Entry<Long, ChannelHandlerContext> entry : activeConnections.entrySet()) {
            Long id = entry.getKey();
            ChannelHandlerContext ctx = entry.getValue();
            String username = ctx.channel().attr(ClientAttributes.USERNAME).get();
            LOGGER.info("Session {}: User: {}, Channel: {}, Active: {}",
                id, username != null ? username : "N/A", ctx.channel().id().asShortText(), ctx.channel().isActive());
        }

        LOGGER.info("=== End Connection Activity Report ===");
    }
}
