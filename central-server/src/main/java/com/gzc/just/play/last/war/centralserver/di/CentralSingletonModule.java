package com.gzc.just.play.last.war.centralserver.di;

import javax.inject.Singleton;

import dagger.Module;
import dagger.Provides;

import com.gzc.just.play.last.war.centralserver.battle.BattleIdGenerator;
import com.gzc.just.play.last.war.centralserver.battle.BattleManager;
import com.gzc.just.play.last.war.centralserver.bootstrap.ActorCommandSink;
import com.gzc.just.play.last.war.centralserver.config.CentralServerConfig;
import com.gzc.just.play.last.war.centralserver.global.CentralGlobalActorRuntime;
import com.gzc.just.play.last.war.centralserver.global.DispatchCommandSink;
import com.gzc.just.play.last.war.centralserver.service.MatchmakingService;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;

/**
 * 中心服进程级单例的编译期转发模块：把 seed 的具名字段逐条暴露给 DI 图，
 * 并提供由图构造的全局 actor。SHALL NOT 出现第二套单例入口。
 */
@Module
public final class CentralSingletonModule {

    private CentralSingletonModule() {
    }

    /**
     * 转发中心服配置值对象。
     *
     * @param seed 进程级单例显式集合
     * @return 中心服配置值对象
     */
    @Provides
    @Singleton
    static CentralServerConfig provideConfig(CentralProcessSingletonSeed seed) {
        return seed.getConfig();
    }

    /**
     * 转发中心服角色专属的服务器间连接管理器。
     *
     * @param seed 进程级单例显式集合
     * @return 服务器间连接管理器
     */
    @Provides
    @Singleton
    static ServerConnectionManager provideServerConnectionManager(CentralProcessSingletonSeed seed) {
        return seed.getServerConnectionManager();
    }

    /**
     * 转发匹配业务状态中心。
     *
     * @param seed 进程级单例显式集合
     * @return 匹配业务状态中心
     */
    @Provides
    @Singleton
    static MatchmakingService provideMatchmakingService(CentralProcessSingletonSeed seed) {
        return seed.getMatchmakingService();
    }

    /**
     * 转发战斗业务状态中心。
     *
     * @param seed 进程级单例显式集合
     * @return 战斗业务状态中心
     */
    @Provides
    @Singleton
    static BattleManager provideBattleManager(CentralProcessSingletonSeed seed) {
        return seed.getBattleManager();
    }

    /**
     * 转发全局唯一 battleId 发号器。
     *
     * <p>经 {@code provideBattleManager(seed)} 取得启动壳构造的同一个
     * {@code BattleManager}，再取其发号器：SHALL NOT 在此新建第二套发号器。
     *
     * @param battleManager 战斗业务状态中心
     * @return 全局唯一 battleId 发号器
     */
    @Provides
    @Singleton
    static BattleIdGenerator provideBattleIdGenerator(BattleManager battleManager) {
        return battleManager.getBattleIdGenerator();
    }

    /**
     * 由图构造中心服全局 actor。
     *
     * @return 中心服全局 actor（50ms 主循环驱动时钟）
     */
    @Provides
    @Singleton
    static CentralGlobalActorRuntime provideGlobalActor() {
        return new CentralGlobalActorRuntime();
    }

    /**
     * 由图构造方向感知命令通道：同一单例既供桥接执行器，也供启动壳注入入站 handler。
     *
     * @param globalActor 由图构造的中心服全局 actor
     * @return 方向感知命令通道
     */
    @Provides
    @Singleton
    static DispatchCommandSink provideDispatchCommandSink(CentralGlobalActorRuntime globalActor) {
        return new ActorCommandSink(globalActor);
    }
}
