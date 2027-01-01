package com.gzc.just.play.last.war.sceneserver.config;

import javax.inject.Singleton;

import dagger.BindsInstance;
import dagger.Component;

import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleHeroTypeAssignAccess;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.process.BattleService;
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;

/**
 * 战斗服务的编译期子图：装配期依赖经 {@code @BindsInstance} 提供，
 * 显式工厂只做 provision 转发，SHALL NOT 手写 {@code new} 构造第二套实例。
 */
@Singleton
@Component(modules = SceneMiscModule.class)
public interface BattleServiceComponent {

    /** 获取由图构造的战斗服务。 */
    BattleService battleService();

    /** 构建器：六个装配期依赖由显式工厂提供。 */
    @Component.Builder
    interface Builder {
        /** 绑定战斗阶段时长配置。 */
        @BindsInstance
        Builder battlePhaseDurations(BattlePhaseDurationConfig config);

        /** 绑定英雄出生配置表。 */
        @BindsInstance
        Builder heroBirthConfig(HeroBirthConfigManager manager);

        /** 绑定增强战斗会话管理器。 */
        @BindsInstance
        Builder enhancedBattleSessionManager(EnhancedBattleSessionManager manager);

        /** 绑定 Gate 出口管理器。 */
        @BindsInstance
        Builder gateServerManager(GateServerManager manager);

        /** 绑定英雄兵种分配能力。 */
        @BindsInstance
        Builder heroTypeAssigner(BattleHeroTypeAssignAccess assigner);

        /** 绑定单位配置表。 */
        @BindsInstance
        Builder unitConfig(UnitConfigManager manager);

        /** 构建编译期子图。 */
        BattleServiceComponent build();
    }

    /** 按装配期依赖创建子图，供显式工厂转发。 */
    static BattleServiceComponent create(BattlePhaseDurationConfig battlePhaseDurations,
        HeroBirthConfigManager heroBirthConfig, EnhancedBattleSessionManager enhancedBattleSessionManager,
        GateServerManager gateServerManager, BattleHeroTypeAssignAccess heroTypeAssigner,
        UnitConfigManager unitConfig) {
        return DaggerBattleServiceComponent.builder()
            .battlePhaseDurations(battlePhaseDurations)
            .heroBirthConfig(heroBirthConfig)
            .enhancedBattleSessionManager(enhancedBattleSessionManager)
            .gateServerManager(gateServerManager)
            .heroTypeAssigner(heroTypeAssigner)
            .unitConfig(unitConfig)
            .build();
    }
}
