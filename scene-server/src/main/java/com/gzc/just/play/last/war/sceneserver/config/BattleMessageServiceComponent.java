package com.gzc.just.play.last.war.sceneserver.config;

import javax.inject.Singleton;

import dagger.BindsInstance;
import dagger.Component;

import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.service.BattleMessageService;

/**
 * 战斗消息服务的编译期子图：装配期运行期依赖经 {@code @BindsInstance} 提供，
 * 显式工厂只做 provision 转发，SHALL NOT 手写 {@code new} 构造第二套实例。
 */
@Singleton
@Component(modules = SceneMiscModule.class)
public interface BattleMessageServiceComponent {

    /** 获取由图构造的战斗消息服务。 */
    BattleMessageService battleMessageService();

    /** 构建器：四个装配期依赖由显式工厂提供。 */
    @Component.Builder
    interface Builder {
        /** 绑定增强战斗会话管理器。 */
        @BindsInstance
        Builder enhancedBattleSessionManager(EnhancedBattleSessionManager manager);

        /** 绑定 Gate 出口管理器。 */
        @BindsInstance
        Builder gateServerManager(GateServerManager manager);

        /** 绑定战斗阶段时长配置。 */
        @BindsInstance
        Builder battlePhaseDurations(BattlePhaseDurationConfig config);

        /** 绑定 Scene 角色专属连接管理器。 */
        @BindsInstance
        Builder serverConnectionManager(ServerConnectionManager manager);

        /** 构建编译期子图。 */
        BattleMessageServiceComponent build();
    }

    /** 按装配期依赖创建子图，供显式工厂转发。 */
    static BattleMessageServiceComponent create(EnhancedBattleSessionManager enhancedBattleSessionManager,
        GateServerManager gateServerManager, BattlePhaseDurationConfig battlePhaseDurations,
        ServerConnectionManager serverConnectionManager) {
        return DaggerBattleMessageServiceComponent.builder()
            .enhancedBattleSessionManager(enhancedBattleSessionManager)
            .gateServerManager(gateServerManager)
            .battlePhaseDurations(battlePhaseDurations)
            .serverConnectionManager(serverConnectionManager)
            .build();
    }
}
