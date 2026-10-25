package com.gzc.just.play.last.war.common.handler;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.serializer.AutoMessageDeserializerFactory;
import com.gzc.just.play.last.war.common.serializer.MessageDeserializer;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;


/**
 * 服务器会话类，封装一个连接的消息处理逻辑
 * 每个会话对应一个虚拟线程，可用于各种服务器
 */
public class ServerSession {

    /**
     * 连接在 {@code AskRegiste} 阶段登记到的发送方。
     *
     * 同值不同义的消息无法靠 msgId 区分（8193 同时是 GSToCS.AskPing 与 SSToCS.AskPing），
     * 只能靠对端在连接上登记的身份（对齐 C++ 的 ICSGSInfo / ICSSSInfo 两种会话）。
     * 由各 {@code AskRegiste} handler 写入，{@code ServerSession} 入站路由优先取它。
     */
    public static final io.netty.util.AttributeKey<MessageHandler.MessagePeer> REGISTERED_PEER =
            io.netty.util.AttributeKey.valueOf("serverSession.registeredPeer");

    private static final Logger logger = LoggerFactory.getLogger(ServerSession.class);
    private static final Map<VirtualThreadServerFramework.ServerType, String> SERVER_MODULE_MAP = Map.of(
        VirtualThreadServerFramework.ServerType.GATE_SERVER, "gate-server",
        VirtualThreadServerFramework.ServerType.LOGIN_SERVER, "login-server",
        VirtualThreadServerFramework.ServerType.BALANCE_SERVER, "balance-server",
        VirtualThreadServerFramework.ServerType.CENTRAL_SERVER, "central-server",
        VirtualThreadServerFramework.ServerType.SCENE_SERVER, "scene-server",
        VirtualThreadServerFramework.ServerType.ROBOT_CLIENT, "robot-client"
    );
    
    private final long sessionId;
    private final ChannelHandlerContext ctx;
    private final VirtualThreadServerFramework.ServerType serverType;
    private final MessageHandlerManager handlerManager;

    /** 所在监听端口固定的入站发送方（C++ SSPort / GSPort 语义）；null 表示不固定 */
    private final MessageHandler.MessagePeer fixedInboundPeer;
    private final Thread processingThread;
    private final AtomicBoolean running;
    private final String moduleName;
    
    // 消息队列，线程安全
    private final ConcurrentLinkedQueue<MessageContext> messageQueue = new ConcurrentLinkedQueue<>();
    

    /**
     * 消息上下文，封装消息和相关信息
     */
    public static class MessageContext {
        private final int messageId;
        private final byte[] messageBytes;
        private final long timestamp;
        
        public MessageContext(int messageId, byte[] messageBytes) {
            this.messageId = messageId;
            this.messageBytes = messageBytes;
            this.timestamp = System.currentTimeMillis();
        }
        
        public int getMessageId() {
            return messageId;
        }
        
        public byte[] getMessageBytes() {
            return messageBytes;
        }
        
        public long getTimestamp() {
            return timestamp;
        }
    }
    
    /**
     * 构造函数
     * @param sessionId 会话ID
     * @param ctx Netty通道上下文
     * @param serverType 服务器类型
     * @param handlerManager 消息处理器管理器
     */
    /**
     * 入站连接的默认发送方。
     *
     * ServerSession 同时服务客户端连接与服务器间连接，而连接本身不带对端类型标记，
     * 因此只能按本服务器的类型静态判定：
     * - Gate / Login / Balance 的监听端口只接客户端（40001 / 30001 / 7001）；
     * - Central / Scene 的监听端口只接 GateServer（30003 / 51001）；
     * - RobotClient 扮演客户端角色，收的是服务器下发消息。
     *
     * 服务器间消息不走 ServerSession，而是由 ServerConnectionManager 的回调直接调用
     * processMessage(...)，那里使用 SERVER 命名空间。
     */
    private static final Map<VirtualThreadServerFramework.ServerType, List<MessageHandler.MessagePeer>>
            INBOUND_PEER_CANDIDATES = Map.of(
            VirtualThreadServerFramework.ServerType.GATE_SERVER, List.of(MessageHandler.MessagePeer.GC),
            VirtualThreadServerFramework.ServerType.LOGIN_SERVER, List.of(MessageHandler.MessagePeer.GC),
            VirtualThreadServerFramework.ServerType.BALANCE_SERVER, List.of(MessageHandler.MessagePeer.GC),
            VirtualThreadServerFramework.ServerType.ROBOT_CLIENT, List.of(MessageHandler.MessagePeer.GC),
            VirtualThreadServerFramework.ServerType.CENTRAL_SERVER,
                    List.of(MessageHandler.MessagePeer.GS, MessageHandler.MessagePeer.SS),
            VirtualThreadServerFramework.ServerType.SCENE_SERVER,
                    List.of(MessageHandler.MessagePeer.GS, MessageHandler.MessagePeer.CS)
    );

    /**
     * 入站连接的发送方候选（有序，首选在前）。
     *
     * 首选值与历史行为一致，仅在首选未注册任何 handler 时才回退到后续候选——
     * 例如 SceneServer 的 CSToSS.CreateBattle(16500) 只存在于 CS 命名空间。
     */
    /**
     * 入站路由使用的发送方列表。
     *
     * 优先取连接在 {@code AskRegiste} 阶段登记到的发送方（{@link #REGISTERED_PEER}）——
     * 同值不同义的消息（8193 同时是 GSToCS.AskPing 与 SSToCS.AskPing）只有靠登记才能区分；
     * 未登记的连接才回退到 {@link #INBOUND_PEER_CANDIDATES}（按本服务器类型的候选）。
     */
    private List<MessageHandler.MessagePeer> inboundPeerCandidates() {
        return resolveInboundPeers(serverType, fixedInboundPeer, registeredPeer());
    }

    /** 本连接登记到的发送方；未登记返回 null */
    private MessageHandler.MessagePeer registeredPeer() {
        return ctx != null ? ctx.channel().attr(REGISTERED_PEER).get() : null;
    }

    /**
     * 入站发送方判定（抽成纯函数便于单测）：已登记 → 只用登记的；未登记 → 用候选列表。
     */
    static List<MessageHandler.MessagePeer> resolveInboundPeers(
            VirtualThreadServerFramework.ServerType serverType,
            MessageHandler.MessagePeer fixedByPort,
            MessageHandler.MessagePeer registered) {
        if (fixedByPort != null) {
            return List.of(fixedByPort);
        }
        if (registered != null) {
            return List.of(registered);
        }
        return INBOUND_PEER_CANDIDATES.getOrDefault(serverType, List.of(MessageHandler.MessagePeer.GS));
    }

    private MessageHandler.MessagePeer inboundPeer() {
        return inboundPeerCandidates().get(0);
    }

    public ServerSession(long sessionId, ChannelHandlerContext ctx, 
                      VirtualThreadServerFramework.ServerType serverType,
                      MessageHandlerManager handlerManager) {
        this(sessionId, ctx, serverType, handlerManager, null);
    }

    /**
     * @param fixedInboundPeer 所在监听端口固定的入站发送方（C++ SSPort / GSPort 语义）；
     *        非空时该连接的所有入站消息都按它判定，不再使用候选列表
     */
    public ServerSession(long sessionId, ChannelHandlerContext ctx, 
                      VirtualThreadServerFramework.ServerType serverType,
                      MessageHandlerManager handlerManager,
                      MessageHandler.MessagePeer fixedInboundPeer) {
        this.sessionId = sessionId;
        this.ctx = ctx;
        this.serverType = serverType;
        this.handlerManager = handlerManager;
        this.fixedInboundPeer = fixedInboundPeer;
        this.running = new AtomicBoolean(false);
        this.moduleName = SERVER_MODULE_MAP.get(serverType);
        
        // 创建并启动专用的虚拟线程（虚拟线程默认就是守护线程）
        this.processingThread = Thread.ofVirtual()
                .name(serverType.getCode() + "-Session-" + sessionId)
                .start(this::processMessagesLoop);

    }
    
    /**
     * 启动会话处理
     */
    public void start() {
        running.set(true);
        logger.info("Started server session: {} for server: {} in thread: {}", 
                   sessionId, serverType.getName(), Thread.currentThread().getName());
    }
    
    /**
     * 停止会话处理
     */
    public void stop() {
        running.set(false);
        
        // 等待处理线程结束
        if (processingThread != null && processingThread.isAlive()) {
            try {
                processingThread.join(2000); // 最多等待2秒
            } catch (InterruptedException e) {
                logger.warn("Interrupted while waiting for session thread to stop: {} for server: {}", 
                          sessionId, serverType.getName(), e);
                Thread.currentThread().interrupt();
            }
        }
        
        logger.info("Stopped server session: {} for server: {}", sessionId, serverType.getName());
    }
    
    /**
     * 提交消息到处理队列
     * @param messageId 消息ID
     * @param messageBytes 消息字节数组
     * @return 是否成功提交
     */
    public boolean submitMessage(int messageId, byte[] messageBytes) {
        if (!running.get()) {
            logger.warn("Session {} is not running for server: {}, ignoring message: {}", 
                       sessionId, serverType.getName(), messageId);
            return false;
        }
        
        // 查找消息处理器（按本服务器入站连接的发送方候选顺序）
        SimpleMessageHandler handler = handlerManager.findHandler(messageId, inboundPeerCandidates());
        if (handler == null) {
            String messageName = handlerManager.getMessageName(messageId, inboundPeer());
            logger.error("submitMessage error,No handler found for message: {} (ID: {}) in session: {} for server: {}",
                       messageName, messageId, sessionId, serverType.getName());
            return false;
        }
        
        // 将消息加入队列
        MessageContext messageContext = new MessageContext(messageId, messageBytes);
        messageQueue.offer(messageContext);
        
        logger.debug("Submitted message {} (ID: {}) to session {} for server: {} queue size: {}", 
                    handlerManager.getMessageName(messageId, inboundPeer()), messageId, sessionId, 
                    serverType.getName(), messageQueue.size());
        
        return true;
    }
    
    /**
     * 处理消息的主循环
     * 在专用的虚拟线程中运行
     */
    private void processMessagesLoop() {
        logger.info("Started message processing loop for session: {} for server: {} in thread: {}", 
                   sessionId, serverType.getName(), Thread.currentThread().getName());
        
        try {
            while (running.get() && !Thread.currentThread().isInterrupted()) {
                try {
                    // 从队列中取出消息
                    MessageContext messageContext = messageQueue.poll();
                    if (messageContext == null) {
                        // 没有消息时短暂休眠，避免空转
                        Thread.sleep(1);
                        continue;
                    }
                    
                    // 处理消息
                    processMessage(messageContext);
                    
                } catch (InterruptedException e) {
                    logger.info("Session {} processing thread interrupted for server: {}", 
                               sessionId, serverType.getName());
                    break;
                } catch (Exception e) {
                    logger.error("Error in session {} processing loop for server: {}", 
                               sessionId, serverType.getName(), e);
                }
            }
        } finally {
            // 处理剩余消息
            while (!messageQueue.isEmpty()) {
                MessageContext messageContext = messageQueue.poll();
                if (messageContext != null) {
                    try {
                        processMessage(messageContext);
                    } catch (Exception e) {
                        logger.error("Error processing remaining message in session: {} for server: {}", 
                                   sessionId, serverType.getName(), e);
                    }
                }
            }
            
            logger.info("Stopped message processing loop for session: {} for server: {}", 
                       sessionId, serverType.getName());
        }
    }
    
    /**
     * 处理单个消息
     * 使用统一的反序列化器注册表获取反序列化器
     * @param messageContext 消息上下文
     */
    private void processMessage(MessageContext messageContext) {
        int messageId = messageContext.getMessageId();
        byte[] messageBytes = messageContext.getMessageBytes();
        
        try {
            // 查找消息处理器（按本服务器入站连接的发送方候选顺序）
            SimpleMessageHandler messageHandler = handlerManager.findHandler(messageId, inboundPeerCandidates());
            if (messageHandler == null) {
                String messageName = handlerManager.getMessageName(messageId, inboundPeer());
                logger.error("processMessage error,No handler found for message: {} (ID: {}) in session: {} for server: {}",
                           messageName, messageId, sessionId, serverType.getName());
                return;
            }
            
            // 从统一注册表获取反序列化器
            MessageDeserializer deserializer = moduleName != null
                ? AutoMessageDeserializerFactory.getDeserializerStatic(messageId, moduleName)
                : AutoMessageDeserializerFactory.getDeserializerStatic(messageId);
            if (deserializer == null) {
                logger.error("[MISSING_DESERIALIZER] No deserializer registered for message ID: {} (Name: {}). " +
                           "Message will be DISCARDED! Please ensure @MessageDeserializer is configured in the corresponding DeserializerConfig class.", 
                           messageId, handlerManager.getMessageName(messageId, inboundPeer()));
                return;
            }
            

            // 反序列化消息
            Object message = deserializer.deserialize(messageBytes);
            if (message == null) {
                logger.error("Failed to deserialize message: {} (ID: {}) in session: {} for server: {}", 
                           handlerManager.getMessageName(messageId, inboundPeer()), messageId, sessionId, serverType.getName());
                return;
            }
            
            // 设置当前消息ID到Channel属性，以便Handler可以使用（例如转发器需要知道原始消息ID）
            ctx.channel().attr(VirtualThreadNettyServer.ServerAttributes.CURRENT_MSG_ID).set(messageId);

            // 处理消息
            messageHandler.handle(message, ctx);
            
        } catch (Exception e) {
            logger.error("Error processing message {} (ID: {}) in session: {} for server: {}", 
                        handlerManager.getMessageName(messageId, inboundPeer()), messageId, sessionId, serverType.getName(), e);
        }
    }
    
    /**
     * 获取会话ID
     */
    public long getSessionId() {
        return sessionId;
    }
    
    /**
     * 获取通道上下文
     */
    public ChannelHandlerContext getChannelContext() {
        return ctx;
    }
    
    /**
     * 获取服务器类型
     */
    public VirtualThreadServerFramework.ServerType getServerType() {
        return serverType;
    }
    
    /**
     * 获取当前队列中的消息数量
     */
    public int getQueueSize() {
        return messageQueue.size();
    }
    
    /**
     * 检查会话是否正在运行
     */
    public boolean isRunning() {
        return running.get();
    }
    
    /**
     * 检查会话是否活跃
     */
    public boolean isActive() {
        return running.get() && ctx != null && ctx.channel().isActive();
    }
}