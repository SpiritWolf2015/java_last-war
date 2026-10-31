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
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.common.auth.GateTokenService;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.common.handler.MessageHandlerManager;
import com.gzc.just.play.last.war.common.handler.VirtualThreadNettyServer;
import com.gzc.just.play.last.war.common.handler.VirtualThreadServerFramework;
import com.gzc.just.play.last.war.gateserver.annotation.GcForward;
import com.gzc.just.play.last.war.gateserver.config.GateConnectionManagerConfig;
import com.gzc.just.play.last.war.gateserver.handler.AskPingSSHandler;
import com.gzc.just.play.last.war.gateserver.handler.ClientAttributes;
import com.gzc.just.play.last.war.gateserver.handler.OrderPostToGCFromSSHandler;
import com.gzc.just.play.last.war.gateserver.handler.OrderPostToGCHandler;
import com.gzc.just.play.last.war.gateserver.handler.SimpleLoginHandler;

/**
 * Gate Server的Netty服务器实现
 * 使用虚拟线程处理网关服务器请求
 */
@Component("gateNettyServer")
public class GateNettyServer extends VirtualThreadNettyServer {
    private static final Logger LOGGER = LoggerFactory.getLogger(GateNettyServer.class);

    @Value("${gate.server.port:40001}")
    private int gateServerPort;

    @Value("${gate.server.host:127.0.0.1}")
    private String gateServerHost;

    @Autowired
    private ApplicationContext applicationContext;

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
        try {
            // 从Spring容器中获取Bean，而不是直接new
            if (applicationContext != null) {
                SimpleLoginHandler simpleLoginHandler = applicationContext.getBean(SimpleLoginHandler.class);
                framework.registerHandler(simpleLoginHandler);

                // 使用OrderPostToGC处理器 (CS)
                OrderPostToGCHandler orderPostToGCHandler = applicationContext.getBean(OrderPostToGCHandler.class);
                framework.registerHandler(orderPostToGCHandler);

                // 使用OrderPostToGCFromSSHandler (SS)
                OrderPostToGCFromSSHandler orderPostToGCFromSSHandler =
                    applicationContext.getBean(OrderPostToGCFromSSHandler.class);
                framework.registerHandler(orderPostToGCFromSSHandler);

                // AskPingSS(16385)：由 GateServer 本地回复 GSToGC.PingRet，不再转发给 SceneServer
                // （对齐 C++ GSKernel_MainThread_GCMsgHandler.cpp:93）。
                // 必须在此显式注册：GateServer 不走 @MessageHandler 注解扫描，仅靠注解不会进入注册表。
                AskPingSSHandler askPingSSHandler = applicationContext.getBean(AskPingSSHandler.class);
                framework.registerHandler(askPingSSHandler);

                // 扫描并注册带 @GcForward 的转发器
                registerGcForwarders();
                LOGGER.info("Initialized {} handlers for Gate Server from Spring context",
                    framework.getHandlerManager().getHandlerCount());
            } else {
                LOGGER.error("Gate Server handlers require Spring context for dependency injection");
            }
        } catch (Exception e) {
            LOGGER.error("Error initializing Gate Server handlers", e);
            throw new RuntimeException("Failed to initialize Gate Server handlers", e);
        }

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
        switch (sourceType) {
            case CENTRAL_SERVER:
                return com.gzc.just.play.last.war.common.annotation.MessageHandler.MessagePeer.CS;
            case SCENE_SERVER:
                return com.gzc.just.play.last.war.common.annotation.MessageHandler.MessagePeer.SS;
            case LOGIN_SERVER:
                return com.gzc.just.play.last.war.common.annotation.MessageHandler.MessagePeer.LS;
            case BALANCE_SERVER:
                return com.gzc.just.play.last.war.common.annotation.MessageHandler.MessagePeer.BS;
            default:
                return com.gzc.just.play.last.war.common.annotation.MessageHandler.MessagePeer.GS;
        }
    }

    /**
     * 设置服务器间消息处理
     */
    private void setupServerMessageHandling() {
        if (serverConnectionManager != null) {
            LOGGER.info("Setting up server message handling for Gate Server");

            // 以本地身份 GATE_SERVER 注册：归属由 GateServer 自己的 (发送方 namespace, msgId)
            // 注册表判定，不依赖注册顺序，也不写死 msgId 白名单。
            ServerConnectionManager.ServerMessageHandler gateHandler =
                new ServerConnectionManager.ServerMessageHandler() {
                    @Override
                    public boolean owns(ServerConnectionManager.ServerType sourceType, int messageId) {
                        MessageHandlerManager manager = framework != null ? framework.getHandlerManager() : null;
                        return manager != null && manager.getHandler(messageId, toPeer(sourceType)) != null;
                    }

                    @Override
                    public void handle(ServerConnectionManager.ServerType sourceType, int messageId,
                        byte[] messageData, ChannelHandlerContext ctx) {
                        LOGGER.debug("Handling server message {} from {} server", messageId, sourceType.getName());
                        if (framework != null && framework.getHandlerManager() != null) {
                            framework.getHandlerManager().processMessage(messageId, messageData, null,
                                toPeer(sourceType));
                        } else {
                            LOGGER.error("Framework or HandlerManager is null, cannot process message");
                        }
                    }
                };
            serverConnectionManager.registerServerMessageHandler(
                ServerConnectionManager.ServerType.GATE_SERVER, gateHandler);
        } else {
            LOGGER.error("ServerConnectionManager is null, cannot set up server message handling");
        }
    }

    private void registerGcForwarders() {
        if (applicationContext == null || framework == null || framework.getHandlerManager() == null) {
            LOGGER.warn("Cannot register GC forwarders: applicationContext/framework is null");
            return;
        }
        Map<String, Object> beans = applicationContext.getBeansWithAnnotation(GcForward.class);
        beans.forEach((name, bean) -> {
            if (!(bean instanceof com.gzc.just.play.last.war.common.handler.SimpleMessageHandler)) {
                return;
            }
            com.gzc.just.play.last.war.common.handler.SimpleMessageHandler handler =
                (com.gzc.just.play.last.war.common.handler.SimpleMessageHandler) bean;
            GcForward ann = bean.getClass().getAnnotation(GcForward.class);
            if (ann == null || ann.msgIds().length == 0) {
                LOGGER.warn("Bean {} missing msgIds on @GcForward", name);
                return;
            }
            // 注册默认（不指定 msgId 的）handler
            framework.registerHandler(handler);
            for (int msgId : ann.msgIds()) {
                framework.getHandlerManager().registerHandler(msgId, handler);
                LOGGER.info("Registered GC forwarder {} for msgId {} -> {}", name, msgId, ann.target().getName());
            }
        });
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
        activeConnections.forEach((id, ctx) -> {
            String username = ctx.channel().attr(ClientAttributes.USERNAME).get();
            LOGGER.info("Session {}: User: {}, Channel: {}, Active: {}",
                id, username != null ? username : "N/A", ctx.channel().id().asShortText(), ctx.channel().isActive());
        });

        LOGGER.info("=== End Connection Activity Report ===");
    }
}
