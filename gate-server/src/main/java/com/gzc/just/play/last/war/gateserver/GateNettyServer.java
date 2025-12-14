package com.gzc.just.play.last.war.gateserver;

import com.gzc.just.play.last.war.common.auth.GateTokenService;
import com.gzc.just.play.last.war.common.handler.VirtualThreadNettyServer;
import com.gzc.just.play.last.war.common.handler.VirtualThreadServerFramework;
import com.gzc.just.play.last.war.gateserver.handler.*;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.protobuf.cs.cstogs.CSToGS;
import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import io.netty.channel.ChannelHandlerContext;
import java.util.concurrent.ConcurrentHashMap;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;
import org.springframework.context.annotation.DependsOn;

/**
 * Gate Server的Netty服务器实现
 * 使用虚拟线程处理网关服务器请求
 */
@Component("gateNettyServer")
public class GateNettyServer extends VirtualThreadNettyServer {
    private static final Logger logger = LoggerFactory.getLogger(GateNettyServer.class);

    @Value("${gate.server.port:40001}")
    private int gateServerPort;
    
    @Value("${gate.server.host:127.0.0.1}")
    private String gateServerHost;
    
    @Autowired
    private ApplicationContext applicationContext;

    @Autowired(required = false)
    private GateTokenService gateTokenService;
    
    @Autowired
    private ServerConnectionManager serverConnectionManager;
    
    public GateNettyServer() {
        logger.info("GateNettyServer bean is being constructed");
    }
    
    @PostConstruct
    public void init() {
        logger.info("GateNettyServer post-construct initialization");
        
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
                
                ClientConnectionHandler clientConnectionHandler = applicationContext.getBean(ClientConnectionHandler.class);
                framework.registerHandler(clientConnectionHandler);

                // 使用OrderPostToGC处理器
                OrderPostToGCHandler orderPostToGCHandler = applicationContext.getBean(OrderPostToGCHandler.class);
                framework.registerHandler(orderPostToGCHandler);
                
                // 注册匹配消息转发器
                MatchMessageForwarder matchMessageForwarder = applicationContext.getBean(MatchMessageForwarder.class);
                framework.registerHandler(matchMessageForwarder);
                // 为多个消息 ID 注册同一个转发器
                framework.getHandlerManager().registerHandler(8195, matchMessageForwarder); // CompleteInfo
                framework.getHandlerManager().registerHandler(8281, matchMessageForwarder); // AskAddMatchTeam
                framework.getHandlerManager().registerHandler(8282, matchMessageForwarder); // AskRemoveMatchTeam
                framework.getHandlerManager().registerHandler(8283, matchMessageForwarder); // AskInviteJoinMatchTeam
                framework.getHandlerManager().registerHandler(8284, matchMessageForwarder); // AskStartMatch
                framework.getHandlerManager().registerHandler(8285, matchMessageForwarder); // AskStopMatch

                // 注册场景直连转发（GC->SS: 16385/16386/16387）
                SceneMessageForwarder sceneMessageForwarder = applicationContext.getBean(SceneMessageForwarder.class);
                framework.registerHandler(sceneMessageForwarder);
                framework.getHandlerManager().registerHandler(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskPingSS_VALUE,
                    sceneMessageForwarder);
                framework.getHandlerManager().registerHandler(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskEnterBattle_VALUE,
                    sceneMessageForwarder);
                framework.getHandlerManager().registerHandler(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMoveDir_VALUE,
                    sceneMessageForwarder);
                
                logger.info("Initialized {} handlers for Gate Server from Spring context", framework.getHandlerManager().getHandlerCount());

            } else {
                logger.warn("ApplicationContext not available, handlers cannot be initialized without Spring context");
                // 降级方案：无法直接实例化需要依赖注入的 handlers
                logger.error("Gate Server handlers require Spring context for dependency injection");
            }
        } catch (Exception e) {
            logger.error("Error initializing Gate Server handlers", e);
            throw new RuntimeException("Failed to initialize Gate Server handlers", e);
        }
        
        // 设置服务器间消息处理
        setupServerMessageHandling();
    }
    
    /**
     * 设置服务器间消息处理
     */
    private void setupServerMessageHandling() {
        if (serverConnectionManager != null) {
            logger.info("Setting up server message handling for Gate Server");
            
            serverConnectionManager.setServerMessageHandler((sourceType, messageId, messageData, ctx) -> {
                logger.debug("Handling server message {} from {} server", messageId, sourceType.getName());
                if (messageId == CSToGS.MsgID.eMsgToGSFromCS_OrderPostToGC_VALUE) {
                    if (framework != null && framework.getHandlerManager() != null) {
                        framework.getHandlerManager().processMessage(messageId, messageData, null);
                    } else {
                        logger.warn("Framework or HandlerManager is null, cannot process message");
                    }
                } else {
                    logger.error("Unknown server msg to gate,msgId={} (source: {})", messageId, sourceType.getName());
                }
            });
        } else {
            logger.warn("ServerConnectionManager is null, cannot set up server message handling");
        }
    }
    
    @Override
    protected void onConnectionActive(ChannelHandlerContext ctx) {
        super.onConnectionActive(ctx);
        Long sessionId = ctx.channel().attr(ServerAttributes.SESSION_ID).get();
        if (sessionId != null) {
            ctx.channel().attr(ClientAttributes.SESSION_ID).set(sessionId);
            logger.info("New gate connection from: {} (session={})", ctx.channel().remoteAddress(), sessionId);
            
            // 记录所有活动连接以便调试
            logger.info("Total active connections: {}", activeConnections.size());
        }
    }
    
    @Override
    protected void onConnectionInactive(ChannelHandlerContext ctx) {
        Long sessionId = ctx.channel().attr(ServerAttributes.SESSION_ID).get();
        if (sessionId != null && gateTokenService != null) {
            gateTokenService.releaseSession(sessionId);
        }
        super.onConnectionInactive(ctx);
        logger.debug("Gate connection closed from: {} (session={})", ctx.channel().remoteAddress(), sessionId);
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
        logger.info("=== Connection Activity Report ===");
        logger.info("Total active connections: {}", activeConnections.size());
        activeConnections.forEach((id, ctx) -> {
            Long sessionId = ctx.channel().attr(ClientAttributes.SESSION_ID).get();
            String username = ctx.channel().attr(ClientAttributes.USERNAME).get();
            logger.info("Session {}: User: {}, Channel: {}, Active: {}", 
                       id, username != null ? username : "N/A", ctx.channel().id().asShortText(), ctx.channel().isActive());
        });
        logger.info("=== End Connection Activity Report ===");
    }
}