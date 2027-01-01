package com.gzc.just.play.last.war.sceneserver.config;

import javax.inject.Singleton;

import dagger.BindsInstance;
import dagger.Component;

import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleReconnectAssembler;
import com.gzc.just.play.last.war.sceneserver.process.BattleEntryAppService;
import com.gzc.just.play.last.war.sceneserver.process.BattleService;
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;

/**
 * 入场应用服务的编译期子图：装配期依赖经 {@code @BindsInstance} 提供，
 * 显式工厂只做 provision 转发，SHALL NOT 手写 {@code new} 构造第二套实例。
 */
@Singleton
@Component(modules = SceneMiscModule.class)
public interface BattleEntryAppServiceComponent {

    /** 获取由图构造的入场应用服务。 */
    BattleEntryAppService battleEntryAppService();

    /** 构建器：四个装配期依赖由显式工厂提供。 */
    @Component.Builder
    interface Builder {
        /** 绑定同一次装配构造的战斗服务。 */
        @BindsInstance
        Builder battleService(BattleService service);

        /** 绑定战斗阶段时长配置。 */
        @BindsInstance
        Builder battlePhaseDurations(BattlePhaseDurationConfig config);

        /** 绑定增强战斗会话管理器。 */
        @BindsInstance
        Builder enhancedBattleSessionManager(EnhancedBattleSessionManager manager);

        /** 绑定重连消息装配器。 */
        @BindsInstance
        Builder battleReconnectAssembler(BattleReconnectAssembler assembler);

        /** 构建编译期子图。 */
        BattleEntryAppServiceComponent build();
    }

    /** 按装配期依赖创建子图，供显式工厂转发。 */
    static BattleEntryAppServiceComponent create(BattleService battleService,
        BattlePhaseDurationConfig battlePhaseDurations,
        EnhancedBattleSessionManager enhancedBattleSessionManager,
        BattleReconnectAssembler battleReconnectAssembler) {
        return DaggerBattleEntryAppServiceComponent.builder()
            .battleService(battleService)
            .battlePhaseDurations(battlePhaseDurations)
            .enhancedBattleSessionManager(enhancedBattleSessionManager)
            .battleReconnectAssembler(battleReconnectAssembler)
            .build();
    }
}
