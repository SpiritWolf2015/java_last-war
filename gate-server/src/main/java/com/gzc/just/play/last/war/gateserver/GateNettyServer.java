package com.gzc.just.play.last.war.gateserver;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.inject.Inject;
import javax.inject.Named;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.auth.GateTokenService;
import com.gzc.just.play.last.war.common.connection.ConnectionServerType;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.common.connection.ServerMessageHandler;
import com.gzc.just.play.last.war.common.handler.FrameworkServerType;
import com.gzc.just.play.last.war.common.handler.MessageHandlerManager;
import com.gzc.just.play.last.war.common.handler.ServerAttributes;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.handler.VirtualThreadNettyServer;
import com.gzc.just.play.last.war.gateserver.annotation.GcForward;
import com.gzc.just.play.last.war.gateserver.config.GateConnectionManagerConfig;
import com.gzc.just.play.last.war.gateserver.handler.ClientAttributes;
import com.gzc.just.play.last.war.protobuf.gs.gstoss.GSToSS;

/**
 * Gate Server的Netty服务器实现
 * 使用虚拟线程处理网关服务器请求
 */
public class GateNettyServer extends VirtualThreadNettyServer {
    private static final Logger LOGGER = LoggerFactory.getLogger(GateNettyServer.class);

    private GateTokenService gateTokenService;

    @Inject
    @Named(GateConnectionManagerConfig.BEAN_NAME)
    ServerConnectionManager serverConnectionManager;

    /**
     * 显式注入令牌服务与连接管理器，替代容器对字段的隐式注入。
     *
     * @param gateTokenService Gate 令牌服务
     * @param serverConnectionManager 服务器间连接管理器
     */
    public void configure(GateTokenService gateTokenService, ServerConnectionManager serverConnectionManager) {
        this.gateTokenService = gateTokenService;
        this.serverConnectionManager = serverConnectionManager;
    }

    /** 初始化服务器间消息处理，由启动壳显式调用。 */
    public void init() {
        LOGGER.info("GateNettyServer explicit initialization");

        // 设置服务器间消息处理
        setupServerMessageHandling();
    }

    @Override
    protected FrameworkServerType getServerType() {
        return FrameworkServerType.GATE_SERVER;
    }

    @Override
    protected void initializeHandlers() {
        if (messageHandlerScanner == null) {
            throw new IllegalStateException("MessageHandlerScanner is not available for Gate Server");
        }
        // AskPingSS(16385) 由 GateServer 本地回复（对齐 C++ GSKernel_MainThread_GCMsgHandler.cpp:93），
        // 与其它 handler 一并由显式集合注册，SHALL NOT 再按类型反查容器。
        messageHandlerScanner.registerHandlersForServerType(
            FrameworkServerType.GATE_SERVER, framework);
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
    private static com.gzc.just.play.last.war.common.annotation.MessagePeer toPeer(
        com.gzc.just.play.last.war.common.connection.ConnectionServerType sourceType) {
        if (sourceType == null) {
            return com.gzc.just.play.last.war.common.annotation.MessagePeer.GS;
        }
        if (sourceType == ConnectionServerType.CENTRAL_SERVER) {
            return com.gzc.just.play.last.war.common.annotation.MessagePeer.CS;
        }
        if (sourceType == ConnectionServerType.SCENE_SERVER) {
            return com.gzc.just.play.last.war.common.annotation.MessagePeer.SS;
        }
        if (sourceType == ConnectionServerType.LOGIN_SERVER) {
            return com.gzc.just.play.last.war.common.annotation.MessagePeer.LS;
        }
        if (sourceType == ConnectionServerType.BALANCE_SERVER) {
            return com.gzc.just.play.last.war.common.annotation.MessagePeer.BS;
        }
        return com.gzc.just.play.last.war.common.annotation.MessagePeer.GS;
    }

    /**
     * 设置服务器间消息处理
     */
    private void setupServerMessageHandling() {
        if (serverConnectionManager != null) {
            LOGGER.info("Setting up server message handling for Gate Server");

            // 以本地身份 GATE_SERVER 注册：归属由 GateServer 自己的 (发送方 namespace, msgId)
            // 注册表判定，不依赖注册顺序，也不写死 msgId 白名单。
            ServerMessageHandler gateHandler = new GateServerMessageHandler(this);
            serverConnectionManager.registerServerMessageHandler(
                ConnectionServerType.GATE_SERVER, gateHandler);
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
    boolean ownsServerMessage(ConnectionServerType sourceType, int messageId) {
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
    void handleServerMessage(ConnectionServerType sourceType, int messageId,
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
            FrameworkServerType.GATE_SERVER);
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
        notifySceneUserOffline(sessionId);
    }

    /**
     * 客户端断开后通知 Scene 清理 netinfo，对齐 C++ CGSKernel::OnUserLost
     * （GSKernel_MainThread.cpp:274-289）的收口：否则 battle 仍按旧 (gsid,gcnid) 广播，
     * Gate 侧会持续打印 Client not found or disconnected。
     * C++ 走 GSToCS.UserOffLine -> CS -> CSToSS.NotifyUserOffline 中转；
     * Java 侧 CS 用户会话表尚未移植，改用既有 GSToSS.UserOffLine(16388) 与
     * GSUserOfflineHandler 直接通知 SS，最终效果等价（清 netinfo + 标记战斗内离线）。
     *
     * @param sessionId 断开的客户端 nsid
     */
    void notifySceneUserOffline(Long sessionId) {
        if (sessionId == null || sessionId <= 0 || serverConnectionManager == null) {
            return;
        }
        try {
            GSToSS.UserOffLine msg = GSToSS.UserOffLine.newBuilder()
                .setMgsid(GSToSS.MsgID.eMsgToSSFromGS_UserOffLine)
                .setUsernetid(sessionId.intValue())
                .build();
            serverConnectionManager.sendMsg(ConnectionServerType.SCENE_SERVER,
                GSToSS.MsgID.eMsgToSSFromGS_UserOffLine_VALUE, msg);
            LOGGER.info("Notified Scene about user offline: nsid={}", sessionId);
        } catch (Exception e) {
            LOGGER.error("Failed to notify Scene about user offline: nsid={}", sessionId, e);
        }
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
