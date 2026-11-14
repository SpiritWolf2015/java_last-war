package com.gzc.just.play.last.war.balanceserver.di;

import javax.inject.Singleton;

import dagger.Module;
import dagger.Provides;

import com.gzc.just.play.last.war.balanceserver.global.BalanceGlobalActorRuntime;
import com.gzc.just.play.last.war.balanceserver.manager.ServerManager;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;

/**
 * 平衡服进程级单例的编译期转发模块：把 seed 的具名字段逐条暴露给 DI 图，
 * 并提供由图构造的全局 actor。SHALL NOT 出现第二套单例入口。
 */
@Module
public final class BalanceSingletonModule {

    private BalanceSingletonModule() {
    }

    /**
     * 转发服务器视图管理器。
     *
     * @param seed 进程级单例显式集合
     * @return 服务器视图管理器
     */
    @Provides
    @Singleton
    static ServerManager provideServerManager(ServiceDiscovery serviceDiscovery) {
        return new ServerManager(serviceDiscovery);
    }

    /**
     * 转发 Nacos 服务发现客户端。
     *
     * @param seed 进程级单例显式集合
     * @return Nacos 服务发现客户端
     */
    @Provides
    @Singleton
    static ServiceDiscovery provideServiceDiscovery(BalanceProcessSingletonSeed seed) {
        return seed.getServiceDiscovery();
    }

    /**
     * 由图构造平衡服全局 actor。
     *
     * @return 平衡服全局 actor（无 tick 节拍）
     */
    @Provides
    @Singleton
    static BalanceGlobalActorRuntime provideGlobalActor() {
        return new BalanceGlobalActorRuntime();
    }
}
