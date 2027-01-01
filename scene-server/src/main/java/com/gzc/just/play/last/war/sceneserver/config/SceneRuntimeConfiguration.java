package com.gzc.just.play.last.war.sceneserver.config;

import com.gzc.just.play.last.war.common.config.cs.ConfigPayloadCodec;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleHeroTypeAssigner;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessionRuntimeFactory;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.target.HatePolicy;
import com.gzc.just.play.last.war.sceneserver.battle.target.TargetSelectionService;
import com.gzc.just.play.last.war.sceneserver.bootstrap.SceneProcessConfig;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.move.astar.NavMapManager;
import com.gzc.just.play.last.war.sceneserver.process.BattleSessionRegistry;
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.process.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.process.UserNetRegistry;
import com.gzc.just.play.last.war.sceneserver.util.BattleMessageParser;

/**
 * 场景服运行时散类的显式 bean 清单（8.2d-2-3f 第三子批）。
 *
 * <p>8 个类均由工厂方法按依赖参数构造注入（含同配置类内的方法与 2-3f-1 已提供的
 * 注册表）；字段上 SHALL NOT 残留 {@code @Inject}，无参构造仅兼容历史测试反射注入，
 * SHALL NOT 作为第二套装配入口。
 */
public class SceneRuntimeConfiguration {

    private final SceneRuntimeComponent component = SceneRuntimeComponent.create();

    /** 构造机器人 AI 配置管理器。 */
    public RobotAiConfigManager robotAiConfigManager(ConfigPayloadCodec configPayloadCodec) {
        RobotAiConfigManager manager = component.robotAiConfigManager();
        manager.configureCodec(configPayloadCodec);
        return manager;
    }

    /** 构造英雄兵种分配器，注入单位/英雄配置管理器。 */
    public BattleHeroTypeAssigner battleHeroTypeAssigner(UnitConfigManager unitConfigManager,
        UserHeroConfigManager userHeroConfigManager) {
        return new BattleHeroTypeAssigner(unitConfigManager, userHeroConfigManager, component.battleUserInfoAccess());
    }

    /** 构造战斗会话运行时工厂，注入进程配置值对象。 */
    public BattleSessionRuntimeFactory battleSessionRuntimeFactory(SceneProcessConfig config) {
        return new BattleSessionRuntimeFactory(config, component.battleInfoAccess());
    }

    /** 构造增强战斗会话管理器，注入运行时组件与 Gate 出口。 */
    public EnhancedBattleSessionManager enhancedBattleSessionManager(
        BattleSessionRegistry sessionRegistry, BattleSessionRuntimeFactory runtimeFactory,
        UserNetRegistry userNetRegistry, GateServerManager gateServerManager) {
        return EnhancedBattleSessionManagerComponent
            .create(sessionRegistry, runtimeFactory, userNetRegistry, gateServerManager)
            .enhancedBattleSessionManager();
    }

    /** 构造目标选择服务，注入仇恨策略。 */
    public TargetSelectionService targetSelectionService(HatePolicy hatePolicy,
        CampRelationService campRelationService) {
        return new TargetSelectionService(hatePolicy, campRelationService);
    }

    /** 构造导航地图管理器。 */
    public NavMapManager navMapManager() {
        return component.navMapManager();
    }

    /** 构造战斗消息解析器：表驱动提取 userId，SHALL NOT 持有进程级会话管理器。 */
    public BattleMessageParser battleMessageParser() {
        return component.battleMessageParser();
    }

    /** 构造 GS 连接管理器（端口/密码由装配入口经 {@code configure(...)} 显式注入）。 */
    public GateServerManager gateServerManager() {
        return component.gateServerManager();
    }
}
