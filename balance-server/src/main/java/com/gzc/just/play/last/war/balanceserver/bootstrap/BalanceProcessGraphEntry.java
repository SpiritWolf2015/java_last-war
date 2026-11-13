package com.gzc.just.play.last.war.balanceserver.bootstrap;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.balanceserver.di.BalanceProcessSingletonSeed;
import com.gzc.just.play.last.war.balanceserver.di.BalanceRootComponent;
import com.gzc.just.play.last.war.balanceserver.di.DaggerBalanceRootComponent;
import com.gzc.just.play.last.war.balanceserver.global.BalanceGlobalActorRuntime;
import com.gzc.just.play.last.war.balanceserver.manager.ServerManager;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;

/**
 * 平衡服启动壳的图入口：在 Spring 容器装配完成后一次性构建编译期 DI 图并启动全局 actor。
 *
 * <p>沿用批次 7 的 seed 过渡态：由启动壳把现有进程级对象与外部客户端对象一次性传入图，
 * 业务类注解清除留 8.2d。TCP bind 与 Nacos 注册仍由 {@code VirtualThreadNettyServer}
 * 既有流程承担，本类不重复拉起；SHALL NOT 向图传入 {@code ApplicationContext}，
 * SHALL NOT 容器反查。
 */
@Component
public class BalanceProcessGraphEntry {

    private static final Logger LOGGER = LoggerFactory.getLogger(BalanceProcessGraphEntry.class);

    private final ServerManager serverManager;

    private final ServiceDiscovery serviceDiscovery;

    private BalanceGlobalActorRuntime globalActor;

    /**
     * 构造图入口。
     *
     * @param serverManager 平衡服服务器视图管理器
     * @param serviceDiscovery Nacos 服务发现客户端
     */
    public BalanceProcessGraphEntry(ServerManager serverManager, ServiceDiscovery serviceDiscovery) {
        this.serverManager = serverManager;
        this.serviceDiscovery = serviceDiscovery;
    }

    /** 构建根组件并启动全局 actor。 */
    @PostConstruct
    public void initializeGraph() {
        BalanceProcessSingletonSeed seed = new BalanceProcessSingletonSeed(serverManager, serviceDiscovery);
        BalanceRootComponent component = DaggerBalanceRootComponent.builder()
            .singletonSeed(seed)
            .build();
        globalActor = component.globalActor();
        globalActor.start();
        LOGGER.info("Balance process graph initialized: serverManager={}, globalActor={}",
            component.serverManager().getClass().getSimpleName(), globalActor.getClass().getSimpleName());
    }

    /** 停止全局 actor。 */
    @PreDestroy
    public void shutdownGraph() {
        if (globalActor != null) {
            globalActor.shutdown();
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
}
