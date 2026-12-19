package com.gzc.just.play.last.war.sceneserver.battle.di;

import dagger.Module;
import dagger.Provides;

import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSkillMemory;
import com.gzc.just.play.last.war.sceneserver.battle.finish.BattleFinishRulesService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleRuntimeContext;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSpecializedLifecycle;
import com.gzc.just.play.last.war.sceneserver.battle.manager.DefaultSpecializedLifecycle;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.manager.GuideBattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.GuideSpecializedLifecycle;
import com.gzc.just.play.last.war.sceneserver.battle.manager.NullPlayerBattleStatsProvider;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleRuntimeState;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.move.BattlePathCacheService;
import com.gzc.just.play.last.war.sceneserver.battle.move.MoveRejectStateSyncService;
import com.gzc.just.play.last.war.sceneserver.battle.move.NavigationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleGuideEventService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMovementAppService;
import com.gzc.just.play.last.war.sceneserver.battle.target.DefaultHatePolicy;
import com.gzc.just.play.last.war.sceneserver.battle.target.HatePolicy;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCommandAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCommandAccessImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGatewayHandle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerIntentLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerIntentLookupImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerRuntimeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;
import com.gzc.just.play.last.war.sceneserver.config.BattleFinishProtectConfig;
import com.gzc.just.play.last.war.sceneserver.config.MapBaseConfigManager;

/**
 * 战斗根对象的装配模块：由每场入参创建战斗根对象并完成集中装配。
 *
 * <p>对齐 4.5：战斗级 service 与进程级配置的装配全部由 {@link BattleGraphInitializer} 承担，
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
    BattleSession provideBattleSession(BattleSeed seed,
        BattleGraphInitializer graphInitializer) {
        BattleSession session;
        if (seed.getBattleType() == SceneBattleType.GUIDE1) {
            session = new GuideBattleSession(seed.getBattleId(), seed.getBattleName(),
                seed.getMiniBattleObjNum(), graphInitializer);
        } else {
            session = new BattleSession(seed.getBattleId(), seed.getBattleName(),
                seed.getMiniBattleObjNum(), graphInitializer);
        }
        return session;
    }

    /** 按战斗类型选择生命周期特化钩子，供初始化阶段与图外调用方注入。 */
    @Provides
    @BattleScope
    BattleSpecializedLifecycle provideSpecializedLifecycle(BattleSeed seed,
        GuideSpecializedLifecycle guide, DefaultSpecializedLifecycle normal) {
        return seed.getBattleType() == SceneBattleType.GUIDE1 ? guide : normal;
    }

    /** 构造本场战斗结束规则服务，供初始化阶段注入根对象。 */
    @Provides
    @BattleScope
    BattleFinishRulesService provideFinishRules(MapBaseConfigManager mapBaseConfig,
        BattleFinishProtectConfig protectConfig) {
        return new BattleFinishRulesService(mapBaseConfig, protectConfig);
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
     * 暴露初始化阶段构造的引导事件服务，供战斗级 service 经编译期图注入。
     *
     * @param graphInitializer 本场战斗的初始化阶段
     * @return 与根对象同一实例的引导事件服务
     */
    @Provides
    @BattleScope
    BattleGuideEventService provideGuideEventService(BattleGraphInitializer graphInitializer) {
        return graphInitializer.guideEventService;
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
     * 构造本场移动编排服务，由图入参与战斗级依赖注入，登记到根对象由初始化阶段完成。
     *
     * @param seed 本场战斗入参
     * @param playerRuntimeService 由图提供的玩家运行态服务
     * @param rejectSync 本场移动拒绝状态回显服务
     * @param navigationService 本场导航服务
     * @param capabilityBundle 本场能力发布承载者
     * @return 本场移动编排服务
     */
    @Provides
    @BattleScope
    BattleMovementAppService provideMovementAppService(BattleSeed seed,
        BattlePlayerRuntimeService playerRuntimeService,
        MoveRejectStateSyncService rejectSync, NavigationService navigationService,
        BattleCapabilityBundle capabilityBundle) {
        return new BattleMovementAppService(capabilityBundle,
            playerRuntimeService, rejectSync, navigationService,
            seed.getPlayerBattleStatsProvider() != null ? seed.getPlayerBattleStatsProvider()
                : new NullPlayerBattleStatsProvider());
    }
}
