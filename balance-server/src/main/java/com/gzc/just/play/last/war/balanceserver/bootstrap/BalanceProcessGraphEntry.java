package com.gzc.just.play.last.war.balanceserver.bootstrap;

import java.util.List;
import java.util.Set;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.balanceserver.config.BalanceServerDeserializerConfig;
import com.gzc.just.play.last.war.balanceserver.di.BalanceProcessSingletonSeed;
import com.gzc.just.play.last.war.balanceserver.di.BalanceRootComponent;
import com.gzc.just.play.last.war.balanceserver.di.DaggerBalanceRootComponent;
import com.gzc.just.play.last.war.balanceserver.global.BalanceGlobalActorRuntime;
import com.gzc.just.play.last.war.balanceserver.manager.ServerManager;
import com.gzc.just.play.last.war.common.di.DeserializerConfigContribution;
import com.gzc.just.play.last.war.common.di.HandlerCollectionContribution;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;
import com.gzc.just.play.last.war.common.serializer.DeserializerConfigSource;

/**
 * 平衡服启动壳的图入口：在 Spring 容器装配完成后一次性构建编译期 DI 图并启动全局 actor。
 *
 * <p>8.2d-1 起 {@code ServerManager} 由图直接构造，其订阅 / 取消订阅生命周期由图入口显式接管；
 * 启动壳只提供 {@code ServiceDiscovery} 外部客户端。TCP bind 与 Nacos 注册仍由
 * {@code VirtualThreadNettyServer} 既有流程承担，本类不重复拉起；SHALL NOT 向图传入
 * {@code ApplicationContext}，SHALL NOT 容器反查。
 */
@Component
public class BalanceProcessGraphEntry implements HandlerCollectionContribution, DeserializerConfigContribution {

    private static final Logger LOGGER = LoggerFactory.getLogger(BalanceProcessGraphEntry.class);

    private final List<SimpleMessageHandler> springHandlers;

    private Set<SimpleMessageHandler> handlers = Set.of();

    private final ServiceDiscovery serviceDiscovery;

    private BalanceGlobalActorRuntime globalActor;

    private ServerManager serverManager;

    /**
     * 构造图入口。
     *
     * @param serviceDiscovery Nacos 服务发现客户端
     */
    public BalanceProcessGraphEntry(ServiceDiscovery serviceDiscovery,
        List<SimpleMessageHandler> springHandlers) {
        this.serviceDiscovery = serviceDiscovery;
        this.springHandlers = springHandlers;
    }

    /** 构建根组件、接管服务器管理器生命周期并启动全局 actor。 */
    @PostConstruct
    public void initializeGraph() {
        BalanceProcessSingletonSeed seed = new BalanceProcessSingletonSeed(serviceDiscovery);
        BalanceRootComponent component = DaggerBalanceRootComponent.builder()
            .singletonSeed(seed)
            .springHandlers(springHandlers)
            .build();
        serverManager = component.serverManager();
        serverManager.init();
        globalActor = component.globalActor();
        handlers = component.handlers();
        globalActor.start();
        LOGGER.info("Balance process graph initialized: serverManager={}, globalActor={}",
            serverManager.getClass().getSimpleName(), globalActor.getClass().getSimpleName());
    }

    /** 停止全局 actor 并取消 Nacos 订阅。 */
    @PreDestroy
    public void shutdownGraph() {
        if (globalActor != null) {
            globalActor.shutdown();
        }
        if (serverManager != null) {
            serverManager.shutdown();
        }
    }

    /**
     * 查询当前由图持有的全局 actor。
     *
     * @return 全局 actor，图未初始化时返回 null
     */
    BalanceGlobalActorRuntime getGlobalActor() {
        return globalActor;
    }

    /**
     * 查询当前由图持有的服务器管理器，供启动壳显式清单登记。
     *
     * @return 服务器管理器，图未初始化时返回 null
     */
    public ServerManager getServerManager() {
        return serverManager;
    }

    @Override
    public Set<SimpleMessageHandler> handlers() {
        return handlers;
    }

    /** 贡献本服的反序列化配置源（8.2d-2-4c，替代 @Component 扫描）。 */
    @Override
    public Set<DeserializerConfigSource> configs() {
        return Set.of(new BalanceServerDeserializerConfig());
    }
}
