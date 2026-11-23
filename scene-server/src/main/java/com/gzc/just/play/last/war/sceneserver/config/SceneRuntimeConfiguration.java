package com.gzc.just.play.last.war.sceneserver.config;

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
 * 去 Spring 后 {@code @Value} 字段无注入来源，登记后续 change 补构造注入（见决策 10），
 * SHALL NOT 引入双轨入口。
 */
public class SceneRuntimeConfiguration {

    /** 构造机器人 AI 配置管理器。 */
    public RobotAiConfigManager robotAiConfigManager() {
        return new RobotAiConfigManager();
    }

    /** 构造英雄兵种分配器，注入单位/英雄配置管理器。 */
    public BattleHeroTypeAssigner battleHeroTypeAssigner(UnitConfigManager unitConfigManager,
        UserHeroConfigManager userHeroConfigManager) {
        return new BattleHeroTypeAssigner(unitConfigManager, userHeroConfigManager);
    }

    /** 构造战斗会话运行时工厂，注入进程配置值对象。 */
    public BattleSessionRuntimeFactory battleSessionRuntimeFactory(SceneProcessConfig config) {
        return new BattleSessionRuntimeFactory(config);
    }

    /** 构造增强战斗会话管理器，注入三个运行时组件。 */
    public EnhancedBattleSessionManager enhancedBattleSessionManager(
        BattleSessionRegistry sessionRegistry, BattleSessionRuntimeFactory runtimeFactory,
        UserNetRegistry userNetRegistry) {
        return new EnhancedBattleSessionManager(sessionRegistry, runtimeFactory, userNetRegistry);
    }

    /** 构造目标选择服务，注入仇恨策略。 */
    public TargetSelectionService targetSelectionService(HatePolicy hatePolicy) {
        return new TargetSelectionService(hatePolicy);
    }

    /** 构造导航地图管理器。 */
    public NavMapManager navMapManager() {
        return new NavMapManager();
    }

    /** 构造战斗消息解析器，注入增强会话管理器。 */
    public BattleMessageParser battleMessageParser(
        EnhancedBattleSessionManager enhancedBattleSessionManager) {
        return new BattleMessageParser(enhancedBattleSessionManager);
    }

    /** 构造 GS 连接管理器（端口/密码由装配入口经 {@code configure(...)} 显式注入）。 */
    public GateServerManager gateServerManager() {
        return new GateServerManager();
    }
}
