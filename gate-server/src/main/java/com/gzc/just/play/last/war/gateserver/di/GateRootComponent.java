package com.gzc.just.play.last.war.gateserver.di;

import java.util.List;
import java.util.Set;
import javax.inject.Singleton;

import dagger.BindsInstance;
import dagger.Component;

import com.gzc.just.play.last.war.common.annotation.Nullable;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.gateserver.global.GateGlobalActorRuntime;

/**
 * 网关服进程级根组件：装配进程级单例并对外提供全局 actor 与显式处理器集合。
 *
 * <p>生命周期与进程一致（{@code @Singleton}），由 {@code GateProcessGraphEntry}
 * 启动壳在构造期一次性构建；SHALL NOT 由 Spring 容器持有业务 bean。
 */
@Singleton
@Component(modules = {GateSingletonModule.class, GateHandlerModule.class})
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

    /**
     * 获取由图提供的处理器集合。
     *
     * @return 处理器集合
     */
    Set<SimpleMessageHandler> handlers();

    /** 构建器：进程级单例集合与处理器集合由启动壳在构造期一次性传入。 */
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
         * 绑定启动壳收集的处理器集合（8.2b-2b 过渡态）。
         *
         * @param handlers 处理器集合
         * @return 构建器
         */
        @BindsInstance
        Builder springHandlers(@Nullable List<SimpleMessageHandler> handlers);

        /**
         * 构建进程级根组件。
         *
         * @return 根组件
         */
        GateRootComponent build();
    }
}
