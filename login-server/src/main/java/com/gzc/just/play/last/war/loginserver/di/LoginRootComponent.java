package com.gzc.just.play.last.war.loginserver.di;

import javax.inject.Singleton;

import dagger.BindsInstance;
import dagger.Component;

import com.gzc.just.play.last.war.loginserver.global.LoginGlobalActorRuntime;
import com.gzc.just.play.last.war.loginserver.service.AuthService;

/**
 * 登录服进程级根组件：装配进程级单例并对外提供全局 actor。
 *
 * <p>生命周期与进程一致（{@code @Singleton}），由 {@code LoginProcessGraphEntry}
 * 启动壳在构造期一次性构建；SHALL NOT 由 Spring 容器持有业务 bean。
 */
@Singleton
@Component(modules = LoginSingletonModule.class)
public interface LoginRootComponent {

    /**
     * 获取登录服全局 actor。
     *
     * @return 登录服全局 actor（进程级单例）
     */
    LoginGlobalActorRuntime globalActor();

    /**
     * 获取登录服业务状态中心。
     *
     * @return 业务状态中心（供后续 8.2d 由图注入使用）
     */
    AuthService authService();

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
        Builder singletonSeed(LoginProcessSingletonSeed seed);

        /**
         * 构建进程级根组件。
         *
         * @return 根组件
         */
        LoginRootComponent build();
    }
}
