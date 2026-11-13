package com.gzc.just.play.last.war.robotclient.di;

import javax.inject.Singleton;

import dagger.Module;
import dagger.Provides;

import com.gzc.just.play.last.war.robotclient.NacosServiceWatcher;
import com.gzc.just.play.last.war.robotclient.RobotClientManager;
import com.gzc.just.play.last.war.robotclient.RobotClientProperties;
import com.gzc.just.play.last.war.robotclient.global.RobotGlobalActorRuntime;

/**
 * 机器人客户端进程级单例的编译期转发模块：把 seed 的具名字段逐条暴露给 DI 图，
 * 并提供由图构造的全局 actor。SHALL NOT 出现第二套单例入口。
 */
@Module
public final class RobotSingletonModule {

    private RobotSingletonModule() {
    }

    /**
     * 转发机器人客户端配置值对象。
     *
     * @param seed 进程级单例显式集合
     * @return 机器人客户端配置值对象
     */
    @Provides
    @Singleton
    static RobotClientProperties provideProperties(RobotProcessSingletonSeed seed) {
        return seed.getProperties();
    }

    /**
     * 转发 Nacos 服务发现外部客户端。
     *
     * @param seed 进程级单例显式集合
     * @return Nacos 服务发现外部客户端
     */
    @Provides
    @Singleton
    static NacosServiceWatcher provideNacosServiceWatcher(RobotProcessSingletonSeed seed) {
        return seed.getNacosServiceWatcher();
    }

    /**
     * 转发机器人客户端业务状态中心。
     *
     * @param seed 进程级单例显式集合
     * @return 机器人客户端业务状态中心
     */
    @Provides
    @Singleton
    static RobotClientManager provideRobotClientManager(RobotProcessSingletonSeed seed) {
        return seed.getRobotClientManager();
    }

    /**
     * 由图构造机器人客户端全局 actor。
     *
     * @return 机器人客户端全局 actor（50ms tick 节拍）
     */
    @Provides
    @Singleton
    static RobotGlobalActorRuntime provideGlobalActor() {
        return new RobotGlobalActorRuntime();
    }
}
