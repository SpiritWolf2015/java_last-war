package com.gzc.just.play.last.war.common.handler;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.AnnotationUtils;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.layer.tcpsession.TcpSessionDao;

/**
 * 消息处理器管理器
 * 负责管理和分发消息处理器
 *
 * 注册表按 (namespace, msgId) 两级索引：客户端命名空间（CLIENT）与服务器间命名空间（SERVER）
 * 的 msgId 数值段是重叠的（如 16387 同时是 GSToSS.ReportGCMsg 与 GCToSS.AskMoveDir），
 * 必须分表存放，否则后注册者会静默覆盖先注册者。
 */
public class MessageHandlerManager implements TcpSessionDao {
    private static final Logger LOGGER = LoggerFactory.getLogger(MessageHandlerManager.class);

    // 服务器类型
    private final VirtualThreadServerFramework.ServerType serverType;

    // 消息处理器映射表：namespace -> (msgId -> handler)
    private final ConcurrentHashMap<MessageHandler.MessagePeer,
        ConcurrentHashMap<Integer, SimpleMessageHandler>> handlersByPeer =
            new ConcurrentHashMap<>();

    /**
     * 构造函数
     * @param serverType 服务器类型
     */
    public MessageHandlerManager(VirtualThreadServerFramework.ServerType serverType) {
        this.serverType = serverType;
        LOGGER.info("Initialized MessageHandlerManager for server: {}", serverType.getName());
    }

    /**
     * 注册消息处理器（命名空间取自 handler 自身声明）
     * @param handler 消息处理器
     */
    public void registerHandler(SimpleMessageHandler handler) {
        if (handler == null) {
            LOGGER.warn("Attempted to register null handler for server: {}", serverType.getName());
            return;
        }
        registerHandler(handler.getMessageId(), resolvePeer(handler), handler);
    }

    /**
     * 注册消息处理器（指定消息ID，命名空间取自 handler 自身声明）
     * @param messageId 消息ID
     * @param handler 消息处理器
     */
    public void registerHandler(int messageId, SimpleMessageHandler handler) {
        if (handler == null) {
            LOGGER.warn("Attempted to register null handler for message: {} in server: {}", messageId,
                serverType.getName());
            return;
        }
        registerHandler(messageId, resolvePeer(handler), handler);
    }

    /**
     * 注册消息处理器（显式指定命名空间与消息ID）
     * @param messageId 消息ID
     * @param namespace 命名空间
     * @param handler 消息处理器
     */
    public void registerHandler(int messageId, MessageHandler.MessagePeer namespace, SimpleMessageHandler handler) {
        if (handler == null) {
            LOGGER.warn("Attempted to register null handler for message: {} in server: {}", messageId,
                serverType.getName());
            return;
        }

        checkNoConflict(messageId, namespace, handler);
        table(namespace).put(messageId, handler);
        LOGGER.info("Registered message handler: {} for target message: {} (ID: {}, ns: {}) in server: {}",
            handler.getName(), handler.getName(), messageId, namespace, serverType.getName());
    }

    /**
     * 解析 handler 的发送方：优先取 `MessageHandler(peer = ...)` 注解值，取不到时回退到
     * `SimpleMessageHandler.getMessagePeer()`。
     *
     * 注解只是元数据，不会自动改变接口方法的返回值——若不在这里做桥接，所有 handler 都会落到
     * `getMessagePeer()` 的默认值，按发送方分表就形同虚设（表现为消息找不到 handler）。
     * 用 `AnnotationUtils` 而非 `getClass().getAnnotation()`，以兼容 Spring 代理类。
     */
    private MessageHandler.MessagePeer resolvePeer(SimpleMessageHandler handler) {
        MessageHandler annotation = AnnotationUtils.findAnnotation(handler.getClass(), MessageHandler.class);
        if (annotation != null) {
            return annotation.peer();
        }
        return handler.getMessagePeer();
    }

    /**
     * 注册前校验 (peer, msgId) 未被其他 handler 占用。
     *
     * 历史行为是 handlers.put 静默覆盖，后注册者无声胜出——这正是 SceneServer 16387 事故的成因：
     * AskMoveDirHandler（GC 语义）覆盖掉 SceneReportGCMsgHandler（GS 语义），全部 Gate→Scene 转发包被丢弃，
     * 且只能靠翻启动日志的注册顺序才能定位。这里改为 fail-fast。
     *
     * 同一 handler 对同一 (namespace, msgId) 的重复注册视为幂等，不报错（@GcForward 转发器可能被多次初始化）。
     */
    private void checkNoConflict(int messageId, MessageHandler.MessagePeer namespace, SimpleMessageHandler handler) {
        ConcurrentHashMap<Integer, SimpleMessageHandler> table = handlersByPeer.get(namespace);
        SimpleMessageHandler existing = table == null ? null : table.get(messageId);
        if (existing != null && existing != handler) {
            throw new IllegalStateException(String.format(
                "Message handler conflict in server '%s': (ns=%s, msgId=%d) already bound to '%s' (%s), "
                    + "cannot rebind to '%s' (%s). Different proto namespaces (GC->X vs GS->X) "
                    + "share overlapping msgId ranges; register them under distinct namespaces.",
                serverType.getName(), namespace, messageId,
                existing.getName(), existing.getClass().getName(),
                handler.getName(), handler.getClass().getName()));
        }
    }

    private ConcurrentHashMap<Integer, SimpleMessageHandler> table(MessageHandler.MessagePeer namespace) {
        ConcurrentHashMap<Integer, SimpleMessageHandler> result = handlersByPeer.get(namespace);
        if (result == null) {
            result = new ConcurrentHashMap<>();
            ConcurrentHashMap<Integer, SimpleMessageHandler> existing =
                handlersByPeer.putIfAbsent(namespace, result);
            if (existing != null) {
                result = existing;
            }
        }
        return result;
    }

    /**
     * 获取消息处理器（SERVER 命名空间，兼容旧调用）
     * @param messageId 消息ID
     * @return 消息处理器，如果没有找到则返回null
     */
    public SimpleMessageHandler getHandler(int messageId) {
        return getHandler(messageId, MessageHandler.MessagePeer.GS);
    }

    /**
     * 获取消息处理器（指定命名空间）
     * @param messageId 消息ID
     * @param namespace 命名空间
     * @return 消息处理器，如果没有找到则返回null
     */
    public SimpleMessageHandler getHandler(int messageId, MessageHandler.MessagePeer namespace) {
        ConcurrentHashMap<Integer, SimpleMessageHandler> table = handlersByPeer.get(namespace);
        return table == null ? null : table.get(messageId);
    }

    /**
     * 按候选发送方顺序查找首个命中的 handler。
     *
     * 入站 TCP 连接不带对端类型标记，某些服务器的监听端口会同时承载多个发送方语义
     * （SceneServer 既接 GateServer 的 GSToSS，也接 CentralServer 的 CSToSS，
     * all-in-one 下二者甚至复用同一条连接）。此时只能按候选列表顺序查找：
     * 首选命中即返回，不回退，避免同值不同义的消息被误投。
     *
     * @param messageId  消息ID
     * @param candidates 有序的发送方候选（首选在前）
     * @return 首个命中的 handler；全部未命中返回 null
     */
    public SimpleMessageHandler findHandler(int messageId, List<MessageHandler.MessagePeer> candidates) {
        if (candidates == null) {
            return null;
        }
        for (MessageHandler.MessagePeer peer : candidates) {
            SimpleMessageHandler handler = getHandler(messageId, peer);
            if (handler != null) {
                return handler;
            }
        }
        return null;
    }

    /**
     * 获取消息名称（SERVER 命名空间，兼容旧调用）
     * @param messageId 消息ID
     * @return 消息名称，如果没有找到则返回"Unknown"
     */
    public String getMessageName(int messageId) {
        return getMessageName(messageId, MessageHandler.MessagePeer.GS);
    }

    /**
     * 获取消息名称（指定命名空间）
     */
    public String getMessageName(int messageId, MessageHandler.MessagePeer namespace) {
        var h = getHandler(messageId, namespace);
        return h == null ? "Unknown" : h.getName();
    }

    /**
     * 获取已注册的处理器总数（跨所有命名空间）
     */
    public int getHandlerCount() {
        int total = 0;
        for (ConcurrentHashMap<Integer, SimpleMessageHandler> table : handlersByPeer.values()) {
            total += table.size();
        }
        return total;
    }

    /**
     * 处理消息（SERVER 命名空间，兼容旧调用）
     * @param messageId 消息ID
     * @param messageData 消息数据
     * @param ctx Netty通道上下文
     */
    public void processMessage(int messageId, byte[] messageData, ChannelHandlerContext ctx) {
        processMessage(messageId, messageData, ctx, MessageHandler.MessagePeer.GS);
    }

    /**
     * 处理消息（指定命名空间）
     * @param messageId 消息ID
     * @param messageData 消息数据
     * @param ctx Netty通道上下文
     * @param namespace 命名空间
     */
    public void processMessage(int messageId, byte[] messageData, ChannelHandlerContext ctx,
        MessageHandler.MessagePeer namespace) {
        SimpleMessageHandler handler = getHandler(messageId, namespace);
        if (handler != null) {
            try {
                handler.handle(messageData, ctx);
            } catch (Exception e) {
                LOGGER.error("Error processing message: {} (ns: {}) for server: {}",
                    messageId, namespace, serverType.getName(), e);
            }
        } else {
            LOGGER.error("No handler found for message: {} (ns: {}) for Server: {}",
                messageId, namespace, serverType.getName());
        }
    }

    /**
     * 获取服务器类型
     */
    public VirtualThreadServerFramework.ServerType getServerType() {
        return serverType;
    }

    /**
     * 审计跨发送方的 msgId 重叠。
     *
     * 不同 proto 文件的 msgId 数值段天然重叠（如 16387 同时是 GSToSS.ReportGCMsg、
     * CSToSS.NotifyUserInfo 与 GCToSS.AskMoveDir；8195 同时是 GSToCS.ReportGCMsg 与
     * GCToCS.AskComleteUserInfo），分表之后不再互相覆盖，但仍需登记核对——启动时打印清单。
     */
    public void auditPeerOverlaps() {
        Map<Integer, List<String>> byMsgId = new HashMap<>();
        for (Map.Entry<MessageHandler.MessagePeer, ConcurrentHashMap<Integer, SimpleMessageHandler>> peerEntry
            : handlersByPeer.entrySet()) {
            MessageHandler.MessagePeer peer = peerEntry.getKey();
            for (Map.Entry<Integer, SimpleMessageHandler> handlerEntry : peerEntry.getValue().entrySet()) {
                Integer msgId = handlerEntry.getKey();
                List<String> owners = byMsgId.get(msgId);
                if (owners == null) {
                    owners = new ArrayList<>();
                    byMsgId.put(msgId, owners);
                }
                owners.add(peer + ":'" + handlerEntry.getValue().getName() + "'");
            }
        }
        for (Map.Entry<Integer, List<String>> entry : byMsgId.entrySet()) {
            List<String> owners = entry.getValue();
            if (owners.size() > 1) {
                LOGGER.info("[PEER OVERLAP] server={} msgId={} -> {}",
                    serverType.getName(), entry.getKey(), String.join(" / ", owners));
            }
        }
    }

    /**
     * 列出指定命名空间下的全部注册项，供启动自检使用
     */
    public List<Registration> listRegistrations(MessageHandler.MessagePeer namespace) {
        List<Registration> result = new ArrayList<>();
        ConcurrentHashMap<Integer, SimpleMessageHandler> table = handlersByPeer.get(namespace);
        if (table != null) {
            for (Map.Entry<Integer, SimpleMessageHandler> entry : table.entrySet()) {
                result.add(new Registration(entry.getKey(), namespace, entry.getValue()));
            }
        }
        return result;
    }

    /**
     * 检查是否有 Handler 缺少对应的反序列化器。
     *
     * <p>缺失项 SHALL 在启动阶段显式失败，SHALL NOT 只打日志后继续启动。
     *
     * @param scanner 反序列化器只读注册表
     * @throws IllegalStateException 存在任一「注册了 handler 却没有反序列化器」的消息
     */
    public void checkMissingDeserializers(
        com.gzc.just.play.last.war.common.scanner.MessageDeserializerScanner scanner) {
        if (scanner == null) {
            throw new IllegalStateException("MessageDeserializerScanner is not available at startup");
        }

        List<String> missing = new ArrayList<>();
        for (Map.Entry<MessageHandler.MessagePeer, ConcurrentHashMap<Integer, SimpleMessageHandler>> nsEntry
            : handlersByPeer.entrySet()) {
            MessageHandler.MessagePeer ns = nsEntry.getKey();
            for (Map.Entry<Integer, SimpleMessageHandler> handlerEntry : nsEntry.getValue().entrySet()) {
                Integer msgId = handlerEntry.getKey();
                SimpleMessageHandler handler = handlerEntry.getValue();
                // msgId < 0 代表连接事件/内部事件等"非业务消息"，不需要反序列化器
                if (msgId != null && msgId < 0) {
                    continue;
                }
                if (scanner.getDeserializer(msgId) == null) {
                    String moduleName = serverType.getCode().equals("gate") ? "gate-server"
                        : serverType.getCode().equals("scene") ? "scene-server" : serverType.getCode();
                    if (scanner.getDeserializer(msgId, moduleName) == null) {
                        missing.add(String.format("handler=%s msgId=%s ns=%s", handler.getName(), msgId, ns));
                    }
                }
            }
        }

        if (!missing.isEmpty()) {
            for (String item : missing) {
                LOGGER.error("[CONFIG ERROR] Handler registered but NO Deserializer found: {}. "
                    + "Please add @MessageDeserializer to the corresponding DeserializerConfig.", item);
            }
            throw new IllegalStateException("Missing deserializers at startup: " + missing.size()
                + " handler(s) without deserializer, see [CONFIG ERROR] logs");
        }
    }
}
