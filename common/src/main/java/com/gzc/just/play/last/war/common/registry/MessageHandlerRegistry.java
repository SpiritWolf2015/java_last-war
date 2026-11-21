package com.gzc.just.play.last.war.common.registry;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.handler.VirtualThreadServerFramework;
import com.gzc.just.play.last.war.common.layer.process.ProcessDao;

/**
 * 消息处理器显式注册表：构造期接收由图 / 启动壳提供的处理器集合，按 serverType 分组后只读发布。
 *
 * <p>SHALL NOT 由运行时容器按类型扫描或反查生成集合；集合来源是一处构造参数，
 * 批次 8 各模块接入编译期图后只需替换该参数的提供方，SHALL NOT 逐个改造 handler。
 */
public class MessageHandlerRegistry implements ProcessDao {

    private static final Logger LOGGER = LoggerFactory.getLogger(MessageHandlerRegistry.class);

    private static final Map<VirtualThreadServerFramework.ServerType, MessageHandler.ServerType> SERVER_TYPE_MAP =
        Map.of(
            VirtualThreadServerFramework.ServerType.GATE_SERVER, MessageHandler.ServerType.GATE_SERVER,
            VirtualThreadServerFramework.ServerType.LOGIN_SERVER, MessageHandler.ServerType.LOGIN_SERVER,
            VirtualThreadServerFramework.ServerType.BALANCE_SERVER, MessageHandler.ServerType.BALANCE_SERVER,
            VirtualThreadServerFramework.ServerType.CENTRAL_SERVER, MessageHandler.ServerType.CENTRAL_SERVER,
            VirtualThreadServerFramework.ServerType.SCENE_SERVER, MessageHandler.ServerType.SCENE_SERVER,
            VirtualThreadServerFramework.ServerType.ROBOT_CLIENT, MessageHandler.ServerType.ROBOT_CLIENT);

    private final Map<MessageHandler.ServerType, Map<String, Object>> handlersByServerType;

    /**
     * @param explicitHandlers 由图 / 启动壳显式提供的处理器集合
     */
    public MessageHandlerRegistry(Collection<SimpleMessageHandler> explicitHandlers) {
        Objects.requireNonNull(explicitHandlers, "explicitHandlers");
        Map<MessageHandler.ServerType, Map<String, Object>> grouped = new HashMap<>();
        for (SimpleMessageHandler handler : explicitHandlers) {
            MessageHandler annotation = handler.getClass().getAnnotation(MessageHandler.class);
            if (annotation == null) {
                continue;
            }
            MessageHandler.ServerType[] serverTypes = annotation.serverTypes();
            if (serverTypes.length == 0) {
                serverTypes = MessageHandler.ServerType.values();
            }
            for (MessageHandler.ServerType serverType : serverTypes) {
                Map<String, Object> bucket = grouped.get(serverType);
                if (bucket == null) {
                    bucket = new HashMap<>();
                    grouped.put(serverType, bucket);
                }
                bucket.put(handler.getName(), handler);
            }
        }
        Map<MessageHandler.ServerType, Map<String, Object>> immutable = new HashMap<>();
        for (Map.Entry<MessageHandler.ServerType, Map<String, Object>> entry : grouped.entrySet()) {
            immutable.put(entry.getKey(), Map.copyOf(entry.getValue()));
        }
        this.handlersByServerType = Map.copyOf(immutable);
        LOGGER.info("Message handler registry initialized: {} explicit handlers, {} server types",
            explicitHandlers.size(), handlersByServerType.size());
    }

    /**
     * 查询适用于指定服务器类型的处理器映射。
     *
     * @param serverType 框架服务器类型
     * @return 按处理器名索引的处理器，未知类型返回空映射
     */
    public Map<String, Object> getHandlersForServerType(VirtualThreadServerFramework.ServerType serverType) {
        MessageHandler.ServerType mappedType = SERVER_TYPE_MAP.get(serverType);
        if (mappedType == null) {
            LOGGER.warn("Unknown server type: {}", serverType);
            return Map.of();
        }
        return handlersByServerType.getOrDefault(mappedType, Map.of());
    }

    /**
     * 查询各服务器类型的已注册处理器数量。
     *
     * @return 按服务器类型索引的处理器数量
     */
    public Map<MessageHandler.ServerType, Integer> registeredCounts() {
        Map<MessageHandler.ServerType, Integer> counts = new HashMap<>();
        for (Map.Entry<MessageHandler.ServerType, Map<String, Object>> entry
            : handlersByServerType.entrySet()) {
            counts.put(entry.getKey(), entry.getValue().size());
        }
        return Map.copyOf(counts);
    }
}
