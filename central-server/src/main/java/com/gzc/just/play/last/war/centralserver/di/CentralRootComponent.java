package com.gzc.just.play.last.war.centralserver.di;

import java.util.List;
import java.util.Set;
import javax.inject.Singleton;

import dagger.BindsInstance;
import dagger.Component;

import com.gzc.just.play.last.war.centralserver.global.CentralActorExecutor;
import com.gzc.just.play.last.war.centralserver.global.CentralGlobalActorRuntime;
import com.gzc.just.play.last.war.centralserver.global.DispatchCommandSink;
import com.gzc.just.play.last.war.centralserver.service.MatchmakingService;
import com.gzc.just.play.last.war.common.annotation.Nullable;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;

/**
 * 中心服进程级根组件：装配进程级单例并对外提供全局 actor 与显式处理器集合。
 *
 * <p>生命周期与进程一致（{@code @Singleton}），由 {@code CentralProcessGraphEntry}
 * 启动壳在构造期一次性构建；SHALL NOT 由 Spring 容器持有业务 bean。
 */
@Singleton
@Component(modules = {CentralSingletonModule.class, CentralHandlerModule.class})
public interface CentralRootComponent {

    /**
     * 获取中心服全局 actor。
     *
     * @return 中心服全局 actor（进程级单例，50ms 主循环驱动时钟）
     */
    CentralGlobalActorRuntime globalActor();

    /**
     * 获取匹配业务状态中心。
     *
     * @return 匹配业务状态中心（供后续 8.2c-6b / 8.2d 由图注入使用）
     */
    MatchmakingService matchmakingService();

    /**
     * 获取由图提供的处理器集合。
     *
     * @return 处理器集合
     */
    Set<SimpleMessageHandler> handlers();

    /** 获取由图构造的方向感知命令通道。 */
    DispatchCommandSink dispatchCommandSink();

    /** 获取由图构造的全局 actor 桥接执行器。 */
    CentralActorExecutor actorExecutor();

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
        Builder singletonSeed(CentralProcessSingletonSeed seed);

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
        CentralRootComponent build();
    }
}
