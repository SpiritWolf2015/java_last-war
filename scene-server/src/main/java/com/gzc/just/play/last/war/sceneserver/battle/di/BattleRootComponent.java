package com.gzc.just.play.last.war.sceneserver.battle.di;

import javax.inject.Singleton;

import dagger.BindsInstance;
import dagger.Component;

import com.gzc.just.play.last.war.sceneserver.global.SceneGlobalActorRuntime;

/**
 * 进程级根组件：装配进程级单例，并对外提供每场战斗组件工厂。
 *
 * <p>生命周期与进程一致（{@code @Singleton}），由 {@code ProcessGraphEntry} 启动壳
 * 在构造期一次性构建；每场战斗通过 {@link BattleComponent.Factory} 派生独立子组件。
 */
@Singleton
@Component(modules = ProcessSingletonModule.class)
public interface BattleRootComponent {

    /**
     * 每场战斗对象图的工厂。
     *
     * @return 战斗组件工厂
     */
    BattleComponent.Factory battleComponentFactory();

    /**
     * 获取场景服进程全局 actor。
     *
     * @return 进程级单例全局 actor
     */
    SceneGlobalActorRuntime globalActor();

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
        Builder singletonSeed(ProcessSingletonSeed seed);

        /**
         * 构建进程级根组件。
         *
         * @return 根组件
         */
        BattleRootComponent build();
    }
}
