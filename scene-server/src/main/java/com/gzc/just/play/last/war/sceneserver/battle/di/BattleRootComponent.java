package com.gzc.just.play.last.war.sceneserver.battle.di;

import javax.inject.Singleton;

import dagger.Component;

/**
 * 进程级根组件：装配 Spring 桥接的进程级单例，并对外提供每场战斗组件工厂。
 *
 * <p>生命周期与进程一致（{@code @Singleton}），由 {@code BattleSessionRuntimeFactory}
 * 在 Spring 容器启动阶段构建一次；每场战斗通过 {@link BattleComponent.Factory} 派生独立子组件。
 */
@Singleton
@Component(modules = SpringBridgeModule.class)
public interface BattleRootComponent {

    /**
     * 每场战斗对象图的工厂。
     *
     * @return 战斗组件工厂
     */
    BattleComponent.Factory battleComponentFactory();

    /** 构建器：进程级单例经 {@link SpringBridgeModule} 一次性传入。 */
    @Component.Builder
    interface Builder {

        /**
         * 注入 Spring 桥接模块。
         *
         * @param module 持有进程级单例的桥接模块
         * @return 构建器
         */
        Builder springBridgeModule(SpringBridgeModule module);

        /**
         * 构建进程级根组件。
         *
         * @return 根组件
         */
        BattleRootComponent build();
    }
}
