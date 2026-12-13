package com.gzc.just.play.last.war.sceneserver.bootstrap;

import java.util.List;
import java.util.Set;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.di.DeserializerConfigContribution;
import com.gzc.just.play.last.war.common.di.HandlerCollectionContribution;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.serializer.DeserializerConfigSource;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleCombatAppService;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleComponent;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleRootComponent;
import com.gzc.just.play.last.war.sceneserver.battle.di.DaggerBattleRootComponent;
import com.gzc.just.play.last.war.sceneserver.battle.di.ProcessSingletonSeed;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleEntryAppService;
import com.gzc.just.play.last.war.sceneserver.battle.goods.BattleGoodsService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessionRuntimeFactory;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.phase.BattlePhaseAppService;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleRecoveryAppService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSpecialActionAppService;
import com.gzc.just.play.last.war.sceneserver.config.AltarBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.BattleFinishProtectConfig;
import com.gzc.just.play.last.war.sceneserver.config.CommonWildMonsterConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideHurtBuildConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapBaseConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapObjConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.SceneFunctionSwitchManager;
import com.gzc.just.play.last.war.sceneserver.config.SceneServerDeserializerConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.global.SceneGlobalActorRuntime;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.move.astar.NavMapManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfigManager;

/**
 * 场景服务器启动壳的图入口：由 {@code SceneRuntimeBootstrap} 显式调用，一次性构建编译期 DI 图并接线到战斗工厂。
 *
 * <p>启动顺序由壳承担：进程级单例集合 → 根组件 → 每场战斗组件工厂 → 战斗工厂接线
 * → 全局 actor 显式接线 → 启动全局 actor（延迟 start，所有接线完成后才拉起）；
 * TCP bind 与 Nacos 注册仍由 {@code VirtualThreadNettyServer} 既有启动流程承担。
 * 批次 8.2c-7 骨架对齐：全局 actor 由图构造、由启动壳显式调用 initializeGraph / shutdownGraph 启停，
 * {@code SceneNettyServer} 不再持有或启停它；SHALL NOT 向图传入 {@code ApplicationContext}，
 * SHALL NOT 容器反查。
 */
@RequiredArgsConstructor
public class ProcessGraphEntry implements HandlerCollectionContribution, DeserializerConfigContribution {

    private static final Logger LOGGER = LoggerFactory.getLogger(ProcessGraphEntry.class);

    private final List<SimpleMessageHandler> springHandlers;

    private Set<SimpleMessageHandler> handlers = Set.of();

    private final SceneProcessConfig config;

    private final BattleSessionRuntimeFactory runtimeFactory;

    private SceneGlobalActorRuntime globalActor;

    private final NavMapManager navMapManager;

    private final GuideHurtBuildConfigManager guideHurtBuildConfig;

    private final MapObjConfigManager mapObjConfig;

    private final AltarBornNpcConfigManager altarBornNpcConfig;

    private final CommonWildMonsterConfigManager commonWildMonsterConfig;

    private final GuideBornNpcConfigManager guideBornNpcConfig;

    private final RobotAiConfigManager robotAiConfig;

    private final PassiveSkillConfigManager passiveSkillConfig;

    private final SkillConfigManager skillConfig;

    private final UnitConfigManager unitConfig;

    private final EnhancedBattleSessionManager enhancedBattleSessionManager;

    private final BattleFinishProtectConfig protectConfig;

    private final MapBaseConfigManager mapBaseConfig;

    private final BattleService battleService;

    private final BattleGoodsService battleGoodsService;

    private final BattleRecoveryAppService battleRecoveryAppService;

    private final BattleSpecialActionAppService battleSpecialActionAppService;

    private final BattleCombatAppService battleCombatAppService;

    private final BattleEntryAppService battleEntryAppService;

    private final BattlePhaseAppService battlePhaseAppService;

    private final GateServerManager gateServerManager;

    private final SceneFunctionSwitchManager functionSwitch;

    /** 构建根组件、接线战斗工厂、接线并启动全局 actor。 */
    public void initializeGraph() {
        ProcessSingletonSeed seed = new ProcessSingletonSeed(navMapManager, guideHurtBuildConfig, mapObjConfig,
            altarBornNpcConfig, commonWildMonsterConfig, guideBornNpcConfig, robotAiConfig, passiveSkillConfig,
            skillConfig, unitConfig, enhancedBattleSessionManager, protectConfig, mapBaseConfig, battleService,
            battleGoodsService, battleRecoveryAppService, battleSpecialActionAppService, battleCombatAppService,
            battleEntryAppService, battlePhaseAppService, gateServerManager, functionSwitch);

        BattleRootComponent component = DaggerBattleRootComponent.builder()
            .singletonSeed(seed)
            .springHandlers(springHandlers)
            .build();
        BattleComponent.Factory componentFactory = component.battleComponentFactory();
        runtimeFactory.initialize(componentFactory, seed);

        globalActor = component.globalActor();
        handlers = component.handlers();
        enhancedBattleSessionManager.setGlobalActor(globalActor);
        globalActor.start();

        LOGGER.info("Process graph initialized: miniBattleObjNum={}, globalActor={}", config.getMiniBattleObjNum(),
            globalActor.getClass().getSimpleName());
    }

    /** 停止由图持有的全局 actor。 */
    public void shutdownGraph() {
        if (globalActor != null) {
            globalActor.shutdown();
        }
    }

    /**
     * 查询当前由图持有的全局 actor。
     *
     * @return 全局 actor，图未初始化时返回 null
     */
    SceneGlobalActorRuntime getGlobalActor() {
        return globalActor;
    }

    @Override
    public Set<SimpleMessageHandler> handlers() {
        return handlers;
    }

    /** 贡献本服的反序列化配置源（8.2d-2-4c，替代 @Component 扫描）。 */
    @Override
    public Set<DeserializerConfigSource> configs() {
        return Set.of(new SceneServerDeserializerConfig());
    }
}
