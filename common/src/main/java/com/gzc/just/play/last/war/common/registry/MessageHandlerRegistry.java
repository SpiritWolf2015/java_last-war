package com.gzc.just.play.last.war.common.registry;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.FrameworkServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.layer.process.ProcessDao;

/**
 * 消息处理器显式注册表：构造期接收由图 / 启动壳提供的处理器集合，按 serverType 分组后只读发布。
 *
 * <p>SHALL NOT 由运行时容器按类型扫描或反查生成集合；集合来源是一处构造参数，
 * 批次 8 各模块接入编译期图后只需替换该参数的提供方，SHALL NOT 逐个改造 handler。
 */
public class MessageHandlerRegistry implements ProcessDao {

    private static final Logger LOGGER = LoggerFactory.getLogger(MessageHandlerRegistry.class);

    private static final Map<FrameworkServerType, ServerType> SERVER_TYPE_MAP =
        Map.of(
            FrameworkServerType.GATE_SERVER, ServerType.GATE_SERVER,
            FrameworkServerType.LOGIN_SERVER, ServerType.LOGIN_SERVER,
            FrameworkServerType.BALANCE_SERVER, ServerType.BALANCE_SERVER,
            FrameworkServerType.CENTRAL_SERVER, ServerType.CENTRAL_SERVER,
            FrameworkServerType.SCENE_SERVER, ServerType.SCENE_SERVER,
            FrameworkServerType.ROBOT_CLIENT, ServerType.ROBOT_CLIENT);

    private final Map<ServerType, Map<String, Object>> handlersByServerType;

    /**
     * @param explicitHandlers 由图 / 启动壳显式提供的处理器集合
     */
    /** 由图构造：构造期显式集合经 @BindsInstance 提供，委托原有只读索引构造。 */
    @Inject
    public MessageHandlerRegistry(ExplicitHandlerCollection collection) {
        this(collection.getHandlers());
    }

    public MessageHandlerRegistry(Collection<SimpleMessageHandler> explicitHandlers) {
        Objects.requireNonNull(explicitHandlers, "explicitHandlers");
        Map<ServerType, Map<String, Object>> grouped = new HashMap<>();
        for (SimpleMessageHandler handler : explicitHandlers) {
            MessageHandler annotation = handler.getClass().getAnnotation(MessageHandler.class);
            if (annotation == null) {
                continue;
            }
            ServerType[] serverTypes = annotation.serverTypes();
            if (serverTypes.length == 0) {
                serverTypes = ServerType.values();
            }
            for (ServerType serverType : serverTypes) {
                Map<String, Object> bucket = grouped.get(serverType);
                if (bucket == null) {
                    bucket = new HashMap<>();
                    grouped.put(serverType, bucket);
                }
                bucket.put(handler.getName(), handler);
            }
        }
        Map<ServerType, Map<String, Object>> immutable = new HashMap<>();
        for (Map.Entry<ServerType, Map<String, Object>> entry : grouped.entrySet()) {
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
    public Map<String, Object> getHandlersForServerType(FrameworkServerType serverType) {
        ServerType mappedType = SERVER_TYPE_MAP.get(serverType);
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
    public Map<ServerType, Integer> registeredCounts() {
        Map<ServerType, Integer> counts = new HashMap<>();
        for (Map.Entry<ServerType, Map<String, Object>> entry
            : handlersByServerType.entrySet()) {
            counts.put(entry.getKey(), entry.getValue().size());
        }
        return Map.copyOf(counts);
    }
}
