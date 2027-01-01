package com.gzc.just.play.last.war.sceneserver.config;

import javax.inject.Singleton;

import dagger.BindsInstance;
import dagger.Component;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessionRuntimeFactory;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.process.BattleSessionRegistry;
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.process.UserNetRegistry;

/**
 * 增强战斗会话管理器的编译期子图：装配期依赖经 {@code @BindsInstance} 提供，
 * 显式工厂只做 provision 转发，SHALL NOT 手写 {@code new} 构造第二套实例。
 */
@Singleton
@Component(modules = SceneMiscModule.class)
public interface EnhancedBattleSessionManagerComponent {

    /** 获取由图构造的增强战斗会话管理器。 */
    EnhancedBattleSessionManager enhancedBattleSessionManager();

    /** 构建器：四个装配期依赖由显式工厂提供。 */
    @Component.Builder
    interface Builder {
        /** 绑定战斗会话注册表。 */
        @BindsInstance
        Builder sessionRegistry(BattleSessionRegistry registry);

        /** 绑定战斗会话运行时工厂。 */
        @BindsInstance
        Builder runtimeFactory(BattleSessionRuntimeFactory factory);

        /** 绑定玩家网络注册表。 */
        @BindsInstance
        Builder userNetRegistry(UserNetRegistry registry);

        /** 绑定 Gate 出口管理器。 */
        @BindsInstance
        Builder gateServerManager(GateServerManager manager);

        /** 构建编译期子图。 */
        EnhancedBattleSessionManagerComponent build();
    }

    /** 按装配期依赖创建子图，供显式工厂转发。 */
    static EnhancedBattleSessionManagerComponent create(BattleSessionRegistry sessionRegistry,
        BattleSessionRuntimeFactory runtimeFactory, UserNetRegistry userNetRegistry,
        GateServerManager gateServerManager) {
        return DaggerEnhancedBattleSessionManagerComponent.builder()
            .sessionRegistry(sessionRegistry)
            .runtimeFactory(runtimeFactory)
            .userNetRegistry(userNetRegistry)
            .gateServerManager(gateServerManager)
            .build();
    }
}
