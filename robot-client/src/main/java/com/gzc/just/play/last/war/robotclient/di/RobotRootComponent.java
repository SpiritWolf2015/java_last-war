package com.gzc.just.play.last.war.robotclient.di;

import java.util.Set;
import javax.inject.Singleton;

import dagger.BindsInstance;
import dagger.Component;

import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.robotclient.RobotClientManager;
import com.gzc.just.play.last.war.robotclient.global.RobotGlobalActorRuntime;

/**
 * 机器人客户端进程级根组件：装配进程级单例并对外提供全局 actor 与显式处理器集合。
 *
 * <p>生命周期与进程一致（{@code @Singleton}），由 {@code RobotProcessGraphEntry}
 * 启动壳在构造期一次性构建；SHALL NOT 由 Spring 容器持有业务 bean。
 */
@Singleton
@Component(modules = {RobotSingletonModule.class, RobotHandlerModule.class})
public interface RobotRootComponent {

    /**
     * 获取机器人客户端全局 actor。
     *
     * @return 机器人客户端全局 actor（进程级单例，50ms tick 节拍）
     */
    RobotGlobalActorRuntime globalActor();

    /**
     * 获取机器人客户端业务状态中心。
     *
     * @return 业务状态中心（供后续 8.2d 由图注入使用）
     */
    RobotClientManager robotClientManager();

    /**
     * 获取由图显式提供的处理器集合。
     *
     * @return 21 个 robot handler，编译期由 {@code @IntoSet} 校验完整性
     */
    Set<SimpleMessageHandler> handlers();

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
        Builder singletonSeed(RobotProcessSingletonSeed seed);

        /**
         * 构建进程级根组件。
         *
         * @return 根组件
         */
        RobotRootComponent build();
    }
}
