package com.gzc.just.play.last.war.sceneserver.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleHeroTypeAssigner;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessionRegistry;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessionRuntimeFactory;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.manager.UserNetRegistry;
import com.gzc.just.play.last.war.sceneserver.battle.target.HatePolicy;
import com.gzc.just.play.last.war.sceneserver.battle.target.TargetSelectionService;
import com.gzc.just.play.last.war.sceneserver.bootstrap.SceneProcessConfig;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.move.astar.NavMapManager;
import com.gzc.just.play.last.war.sceneserver.util.BattleMessageParser;

/**
 * 场景服运行时散类的显式 bean 清单（8.2d-2-3f 第三子批）。
 *
 * <p>8 个类均无 {@code @Conditional} / {@code @Profile}；带参构造器的依赖由
 * {@code @Bean} 方法参数注入（含同配置类内的 bean 与 2-3f-1 已提供的注册表），
 * {@code @Value} 字段仍由 Spring 对 {@code @Bean} 返回对象处理，
 * SHALL NOT 引入双轨入口。
 */
@Configuration
public class SceneRuntimeConfiguration {

    /** 构造机器人 AI 配置管理器。 */
    @Bean
    public RobotAiConfigManager robotAiConfigManager() {
        return new RobotAiConfigManager();
    }

    /** 构造英雄兵种分配器，注入单位/英雄配置管理器。 */
    @Bean
    public BattleHeroTypeAssigner battleHeroTypeAssigner(UnitConfigManager unitConfigManager,
        UserHeroConfigManager userHeroConfigManager) {
        return new BattleHeroTypeAssigner(unitConfigManager, userHeroConfigManager);
    }

    /** 构造战斗会话运行时工厂，注入进程配置值对象。 */
    @Bean
    public BattleSessionRuntimeFactory battleSessionRuntimeFactory(SceneProcessConfig config) {
        return new BattleSessionRuntimeFactory(config);
    }

    /** 构造增强战斗会话管理器，注入三个运行时组件。 */
    @Bean
    public EnhancedBattleSessionManager enhancedBattleSessionManager(
        BattleSessionRegistry sessionRegistry, BattleSessionRuntimeFactory runtimeFactory,
        UserNetRegistry userNetRegistry) {
        return new EnhancedBattleSessionManager(sessionRegistry, runtimeFactory, userNetRegistry);
    }

    /** 构造目标选择服务，注入仇恨策略。 */
    @Bean
    public TargetSelectionService targetSelectionService(HatePolicy hatePolicy) {
        return new TargetSelectionService(hatePolicy);
    }

    /** 构造导航地图管理器。 */
    @Bean
    public NavMapManager navMapManager() {
        return new NavMapManager();
    }

    /** 构造战斗消息解析器，注入增强会话管理器。 */
    @Bean
    public BattleMessageParser battleMessageParser(
        EnhancedBattleSessionManager enhancedBattleSessionManager) {
        return new BattleMessageParser(enhancedBattleSessionManager);
    }

    /** 构造 GS 连接管理器（{@code @Value} 端口/密码字段由容器处理）。 */
    @Bean
    public GateServerManager gateServerManager() {
        return new GateServerManager();
    }
}
