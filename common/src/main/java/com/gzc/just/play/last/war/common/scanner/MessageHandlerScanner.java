package com.gzc.just.play.last.war.common.scanner;

import java.util.Map;
import java.util.Objects;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.handler.VirtualThreadServerFramework;
import com.gzc.just.play.last.war.common.registry.MessageHandlerRegistry;

/**
 * 消息处理器注册入口：把显式注册表里的处理器注册到各服框架。
 *
 * <p>SHALL NOT 依赖 {@code ApplicationContext} 按类型扫描或反查；
 * 处理器集合由 {@link MessageHandlerRegistry} 在构造期一次性提供。
 */
@Component
public class MessageHandlerScanner {

    private static final Logger LOGGER = LoggerFactory.getLogger(MessageHandlerScanner.class);

    private final MessageHandlerRegistry registry;

    /**
     * @param registry 显式处理器注册表
     */
    public MessageHandlerScanner(MessageHandlerRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    /** 启动期自检：确认显式集合已按服务器类型分组就绪。 */
    @PostConstruct
    public void scanAndRegister() {
        LOGGER.info("Message handler registry ready: {}", registry.registeredCounts());
    }

    /**
     * 获取适用于指定服务器类型的处理器映射。
     *
     * @param serverType 框架服务器类型
     * @return 按处理器名索引的处理器
     */
    public Map<String, Object> getHandlersForServerType(VirtualThreadServerFramework.ServerType serverType) {
        return registry.getHandlersForServerType(serverType);
    }

    /**
     * 把适用于指定服务器类型的处理器注册到框架。
     *
     * @param serverType 框架服务器类型
     * @param framework  框架实例
     */
    public void registerHandlersForServerType(VirtualThreadServerFramework.ServerType serverType,
        VirtualThreadServerFramework framework) {
        Map<String, Object> handlers = getHandlersForServerType(serverType);

        for (Object handlerObj : handlers.values()) {
            if (handlerObj instanceof SimpleMessageHandler handler) {
                framework.registerHandler(handler);
                LOGGER.debug("Registered handler: {} for server type: {}", handler.getName(), serverType.getName());
            }
        }

        LOGGER.info("Registered {} handlers for server type: {}", handlers.size(), serverType.getName());

        // 启动自检：打印跨命名空间的 msgId 重叠清单（A5 唯一归属判定由框架注册时保证）
        try {
            if (framework.getHandlerManager() != null) {
                framework.getHandlerManager().auditPeerOverlaps();
            }
        } catch (Exception e) {
            LOGGER.warn("Peer overlap audit failed for server type: {}", serverType.getName(), e);
        }
    }
}
