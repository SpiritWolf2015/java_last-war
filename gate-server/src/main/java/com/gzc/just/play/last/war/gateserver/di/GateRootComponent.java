package com.gzc.just.play.last.war.gateserver.di;

import javax.inject.Singleton;

import dagger.BindsInstance;
import dagger.Component;

import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.gateserver.global.GateGlobalActorRuntime;

/**
 * 网关服进程级根组件：装配进程级单例并对外提供全局 actor。
 *
 * <p>生命周期与进程一致（{@code @Singleton}），由 {@code GateProcessGraphEntry}
 * 启动壳在构造期一次性构建；SHALL NOT 由 Spring 容器持有业务 bean。
 */
@Singleton
@Component(modules = GateSingletonModule.class)
public interface GateRootComponent {

    /**
     * 获取网关服全局 actor。
     *
     * @return 网关服全局 actor（进程级单例，100ms 全局心跳节拍）
     */
    GateGlobalActorRuntime globalActor();

    /**
     * 获取 GateServer 角色专属的服务器间连接管理器。
     *
     * @return 服务器间连接管理器（供后续 8.2d 由图注入使用）
     */
    ServerConnectionManager serverConnectionManager();

    /** 构建器：进程级单例集合由启动壳在构造期一次性传入。 */
    @Component.Builder
    interface Builder {

        /**
         * 绑定进程级单例显式集合。
         *
         * @param seed 由启动壳构造的进程级单例集合
         * @return 构建器
         */
        @BindsInstance
        Builder singletonSeed(GateProcessSingletonSeed seed);

        /**
         * 构建进程级根组件。
         *
         * @return 根组件
         */
        GateRootComponent build();
    }
}
