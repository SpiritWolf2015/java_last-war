package com.gzc.just.play.last.war.sceneserver.battle.di;

import dagger.Module;
import dagger.Provides;

import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSkillMemory;
import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleUnitCombatService;
import com.gzc.just.play.last.war.sceneserver.battle.effect.BattleEffectManager;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleActorRuntime;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleRuntimeContext;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleThreadContext;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleTickDispatcher;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.manager.GuideBattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleRuntimeState;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.move.BattlePathCacheService;
import com.gzc.just.play.last.war.sceneserver.battle.move.BattleUnitMovementService;
import com.gzc.just.play.last.war.sceneserver.battle.move.MoveRejectStateSyncService;
import com.gzc.just.play.last.war.sceneserver.battle.move.NavigationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.ActionStateSyncSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleEffectTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleGoodsRuleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleGuideEventService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMovementAppService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleNotifyService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattlePassiveTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleReconnectSnapshotService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleRobotAiTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSightTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSpawnSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitBehaviorService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.MovementSyncSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.RobotAiSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillStateSyncSystem;
import com.gzc.just.play.last.war.sceneserver.battle.target.DefaultHatePolicy;
import com.gzc.just.play.last.war.sceneserver.battle.target.HatePolicy;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCommandAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCommandAccessImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleDataSource;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccessImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleGuideAccessImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleLifecycleAccessImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleLookupGatewayImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMessageGatewayHandle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGatewayHandle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerIntentLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerIntentLookupImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerRuntimeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitCapabilityGatewayImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookupImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleWorldLifecycleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitCapabilityProvider;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitTable;
import com.gzc.just.play.last.war.sceneserver.config.SceneFunctionSwitchManager;
import com.gzc.just.play.last.war.sceneserver.move.astar.NavMapManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillManager;

/**
 * 战斗根对象的装配模块：由每场入参创建战斗根对象并完成集中装配。
 *
 * <p>对齐 4.5：战斗级 service 与进程级配置的装配全部由 {@link BattleAssembler} 承担，
 * 装配逻辑位于本组件（BattleComponent）内，由 Dagger 编译期校验注入参数；
 * {@link BattleSession} 只接收结果，不再自行 new 战斗级对象。
 *
 * <p>阶段 A：10 个进程级配置管理器收敛为 {@link BattleConfigLookup} 一个窄接口；
 * {@link UnitRegistry} / {@link BattlePlayerRuntimeService} / {@link BattleRuntimeState} /
 * {@link BattleRuntimeContext} / {@link RobotSkillMemory} 由 {@link BattleContextModule}
 * 在编译期图里提供，根对象与 L0 共享同一状态容器、ID 序列与机器人技能态。
 */
@Module
public final class BattleSessionModule {

    /**
     * 由每场入参创建并完成装配的战斗根对象。
     *
     * @param seed 本场战斗入参
     * @param unitRegistry 由图提供的 L0 单位注册表
     * @param playerRuntimeService 由图提供的玩家运行态服务
     * @param configLookup 由图提供的 L0 配置查询能力
     * @param runtimeState 由图提供的运行态共享容器
     * @param runtimeContext 由图提供的随机源与 ID 序列
     * @param robotSkillMemory 由图提供的机器人技能态容器
     * @param navMapManager 导航网格管理器
     * @param functionSwitch 场景功能开关
     * @param unitTable 由图提供的 L0 单位表
     * @param datasource 由图提供的本场统一数据源
     * @return 已装配的战斗根对象
     */
    @Provides
    @BattleScope
    BattleSession provideBattleSession(BattleSeed seed, UnitRegistry unitRegistry,
        BattlePlayerRuntimeService playerRuntimeService, BattleConfigLookup configLookup,
        BattleRuntimeState runtimeState, BattleRuntimeContext runtimeContext,
        RobotSkillMemory robotSkillMemory, NavMapManager navMapManager,
        SceneFunctionSwitchManager functionSwitch, UnitTable unitTable,
        BattleDataSource datasource, BattleEffectChainAccessImpl effectChainAccess,
        BattleUnitSpaceLookupImpl unitSpaceLookup, BattleGuideAccessImpl guideAccess,
        BattleCommandAccessImpl commandAccess, BattleLifecycleAccessImpl lifecycleAccess,
        BattlePlayerIntentLookupImpl playerIntentLookup, BattleNotifyGatewayHandle notifyHandle,
        BattleMessageGatewayHandle messageHandle, BattleLookupGatewayImpl lookupGateway,
        UnitCapabilityProvider capabilityProvider, BattleUnitCombatService combatService,
        BattleUnitMovementService movementService, BattleUnitBehaviorService behaviorService,
        BattleUnitCapabilityGatewayImpl unitCapabilityGateway, BattleCapabilityBundle bundle,
        BattleThreadContext threadContext, BattleTickDispatcher tickDispatcher,
        BattleActorRuntime actorRuntime,
        BattleEffectManager graphEffectManager,
        PassiveSkillManager graphPassiveSkillManager,
        RobotAiSystem graphRobotAiSystem,
        SightSystem graphSightSystem,
        ActionStateSyncSystem graphActionStateSyncSystem,
        BattlePassiveTickSystem graphPassiveTickSystem,
        SkillStateSyncSystem graphSkillStateSyncSystem,
        MovementSyncSystem graphMovementSyncSystem,
        BattleSpawnSystem graphSpawnSystem,
        BattleWorldLifecycleService graphWorldLifecycleService,
        BattleUnitTickSystem graphUnitTickSystem,
        BattleEffectTickSystem graphEffectTickSystem,
        BattleSightTickSystem graphSightTickSystem,
        BattleRobotAiTickSystem graphRobotAiTickSystem,
        BattleReconnectSnapshotService graphReconnectSnapshotService,
        BattleGraphInitializer graphInitializer) {
        BattleSession session;
        if (seed.getBattleType() == SceneBattleType.GUIDE1) {
            session = new GuideBattleSession(seed.getBattleId(), seed.getBattleName(), seed.getMiniBattleObjNum());
        } else {
            session = new BattleSession(seed.getBattleId(), seed.getBattleName(), seed.getMiniBattleObjNum());
        }
        BattleAssembler assembler = new BattleAssembler(session, seed, configLookup,
            navMapManager, functionSwitch, unitRegistry, playerRuntimeService, runtimeState,
            runtimeContext, robotSkillMemory, unitTable, datasource,
            effectChainAccess, unitSpaceLookup, guideAccess, commandAccess, lifecycleAccess,
            playerIntentLookup, notifyHandle, messageHandle, lookupGateway, capabilityProvider,
            combatService, movementService, behaviorService, unitCapabilityGateway, bundle,
            threadContext, tickDispatcher, actorRuntime,
            graphEffectManager, graphPassiveSkillManager, graphRobotAiSystem, graphSightSystem,
            graphActionStateSyncSystem, graphPassiveTickSystem, graphSkillStateSyncSystem, graphMovementSyncSystem,
            graphSpawnSystem, graphWorldLifecycleService, graphUnitTickSystem, graphEffectTickSystem,
            graphSightTickSystem, graphRobotAiTickSystem, graphReconnectSnapshotService);
        graphInitializer.initialize(assembler, session);
        session.attachServices(assembler);
        if (assembler.guideAccess.supportsGuideBattleSpecialization()) {
            session.getCapabilityBundle().enableGuideBattleEventRule();
        }
        return session;
    }

    /**
     * 暴露根对象装配的道具规则服务，供战斗级 service 经编译期图注入。
     *
     * @param session 本场战斗根对象
     * @return 与根对象同一实例的道具规则服务
     */
    @Provides
    @BattleScope
    BattleGoodsRuleService provideGoodsRuleService(BattleSession session) {
        return session.getGoodsRuleService();
    }

    /**
     * 暴露根对象装配的通知服务，供战斗级 service 经编译期图注入。
     *
     * @param session 本场战斗根对象
     * @return 与根对象同一实例的通知服务
     */
    @Provides
    @BattleScope
    BattleNotifyService provideNotifyService(BattleSession session) {
        return session.notifyService();
    }

    /**
     * 暴露战斗命令入口窄接口，供战斗级 service 经编译期图注入。
     *
     * @param impl 由图构造的命令入口承载者
     * @return 本场战斗命令入口
     */
    @Provides
    @BattleScope
    BattleCommandAccess provideCommandAccess(BattleCommandAccessImpl impl) {
        return impl;
    }

    /**
     * 暴露通知网关窄接口，供战斗级 service 经编译期图注入。
     *
     * @param impl 由图构造的通知网关句柄
     * @return 本场通知网关
     */
    @Provides
    @BattleScope
    BattleNotifyGateway provideNotifyGateway(BattleNotifyGatewayHandle impl) {
        return impl;
    }

    /**
     * 暴露玩家意图查询窄接口，供战斗级 service 经编译期图注入。
     *
     * @param impl 由图构造的玩家意图查询承载者
     * @return 本场玩家意图查询
     */
    @Provides
    @BattleScope
    BattlePlayerIntentLookup providePlayerIntentLookup(BattlePlayerIntentLookupImpl impl) {
        return impl;
    }

    /**
     * 暴露根对象装配的引导事件服务，供战斗级 service 经编译期图注入。
     *
     * @param session 本场战斗根对象
     * @return 与根对象同一实例的引导事件服务
     */
    @Provides
    @BattleScope
    BattleGuideEventService provideGuideEventService(BattleSession session) {
        return session.getGuideEventService();
    }

    /**
     * 构造本场移动拒绝状态回显服务，供移动编排与回生桥接注入。
     *
     * @param enhancedBattleSessionManager 进程级广播出口
     * @param capabilityBundle 本场能力发布承载者
     * @return 本场移动拒绝状态回显服务
     */
    @Provides
    @BattleScope
    MoveRejectStateSyncService provideMoveRejectStateSyncService(
        EnhancedBattleSessionManager enhancedBattleSessionManager,
        BattleCapabilityBundle capabilityBundle) {
        return new MoveRejectStateSyncService(enhancedBattleSessionManager, capabilityBundle);
    }

    /**
     * 构造本场导航服务，注入能力发布承载者以取代根对象参数透传。
     *
     * @param capabilityBundle 本场能力发布承载者
     * @return 本场导航服务
     */
    @Provides
    @BattleScope
    NavigationService provideNavigationService(BattleCapabilityBundle capabilityBundle) {
        return new NavigationService(new BattlePathCacheService(), capabilityBundle);
    }

    /**
     * 绑定本场默认仇恨策略到能力域接口，供目标选择服务经编译期图注入。
     *
     * @param impl 由图构造的默认仇恨策略
     * @return 本场仇恨策略接口
     */
    @Provides
    @BattleScope
    HatePolicy provideHatePolicy(DefaultHatePolicy impl) {
        return impl;
    }

    /**
     * 构造本场移动编排服务并登记到根对象，装配期完成以消除运行时 setter 时序陷阱。
     *
     * @param session 本场战斗根对象
     * @param rejectSync 本场移动拒绝状态回显服务
     * @param navigationService 本场导航服务
     * @param capabilityBundle 本场能力发布承载者
     * @return 本场移动编排服务
     */
    @Provides
    @BattleScope
    BattleMovementAppService provideMovementAppService(BattleSession session,
        MoveRejectStateSyncService rejectSync, NavigationService navigationService,
        BattleCapabilityBundle capabilityBundle) {
        BattleMovementAppService movementAppService = new BattleMovementAppService(capabilityBundle,
            session.getPlayerRuntimeService(), rejectSync, navigationService,
            session.getPlayerBattleStatsProvider());
        session.setMovementAppService(movementAppService);
        return movementAppService;
    }
}
