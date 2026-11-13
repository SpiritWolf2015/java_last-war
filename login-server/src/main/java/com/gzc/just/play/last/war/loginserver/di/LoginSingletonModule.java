package com.gzc.just.play.last.war.loginserver.di;

import javax.inject.Singleton;

import dagger.Module;
import dagger.Provides;

import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;
import com.gzc.just.play.last.war.loginserver.config.SDKConfig;
import com.gzc.just.play.last.war.loginserver.global.LoginGlobalActorRuntime;
import com.gzc.just.play.last.war.loginserver.service.AuthService;

/**
 * 登录服进程级单例的编译期转发模块：把 seed 的具名字段逐条暴露给 DI 图，
 * 并提供由图构造的全局 actor。SHALL NOT 出现第二套单例入口。
 */
@Module
public final class LoginSingletonModule {

    private LoginSingletonModule() {
    }

    /**
     * 转发 SDK 平台配置值对象。
     *
     * @param seed 进程级单例显式集合
     * @return SDK 平台配置值对象
     */
    @Provides
    @Singleton
    static SDKConfig provideSdkConfig(LoginProcessSingletonSeed seed) {
        return seed.getSdkConfig();
    }

    /**
     * 转发 Nacos 服务发现客户端。
     *
     * @param seed 进程级单例显式集合
     * @return Nacos 服务发现客户端
     */
    @Provides
    @Singleton
    static ServiceDiscovery provideServiceDiscovery(LoginProcessSingletonSeed seed) {
        return seed.getServiceDiscovery();
    }

    /**
     * 转发登录服业务状态中心。
     *
     * @param seed 进程级单例显式集合
     * @return 登录服业务状态中心
     */
    @Provides
    @Singleton
    static AuthService provideAuthService(LoginProcessSingletonSeed seed) {
        return seed.getAuthService();
    }

    /**
     * 由图构造登录服全局 actor。
     *
     * @return 登录服全局 actor（无 tick 节拍）
     */
    @Provides
    @Singleton
    static LoginGlobalActorRuntime provideGlobalActor() {
        return new LoginGlobalActorRuntime();
    }
}
