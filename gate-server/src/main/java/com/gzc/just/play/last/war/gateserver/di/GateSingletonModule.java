package com.gzc.just.play.last.war.gateserver.di;

import javax.inject.Singleton;

import dagger.Module;
import dagger.Provides;

import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.gateserver.connection.GateServerConnector;
import com.gzc.just.play.last.war.gateserver.global.GateGlobalActorRuntime;

/**
 * 网关服进程级单例的编译期转发模块：把 seed 的具名字段逐条暴露给 DI 图，
 * 并提供由图构造的全局 actor。SHALL NOT 出现第二套单例入口。
 */
@Module
public final class GateSingletonModule {

    private GateSingletonModule() {
    }

    /**
     * 转发 GateServer 角色专属的服务器间连接管理器。
     *
     * @param seed 进程级单例显式集合
     * @return 服务器间连接管理器
     */
    @Provides
    @Singleton
    static ServerConnectionManager provideServerConnectionManager(GateProcessSingletonSeed seed) {
        return seed.getServerConnectionManager();
    }

    /**
     * 转发 GateServer 连接组件。
     *
     * @param seed 进程级单例显式集合
     * @return GateServer 连接组件
     */
    @Provides
    @Singleton
    static GateServerConnector provideGateServerConnector(GateProcessSingletonSeed seed) {
        return seed.getGateServerConnector();
    }

    /**
     * 由图构造网关服全局 actor。
     *
     * @return 网关服全局 actor（100ms 全局心跳节拍）
     */
    @Provides
    @Singleton
    static GateGlobalActorRuntime provideGlobalActor() {
        return new GateGlobalActorRuntime();
    }
}
