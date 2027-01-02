package com.gzc.just.play.last.war.sceneserver.battle.di;

import javax.inject.Singleton;

import dagger.Module;
import dagger.Provides;

import com.gzc.just.play.last.war.sceneserver.config.AltarBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.BattleFinishProtectConfig;
import com.gzc.just.play.last.war.sceneserver.config.CommonWildMonsterConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideHurtBuildConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapBaseConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapObjConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.SceneFunctionSwitchLookup;
import com.gzc.just.play.last.war.sceneserver.config.SceneFunctionSwitchManager;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigLookup;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigLookup;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.global.SceneGlobalActorRuntime;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerLookup;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.move.astar.NavMapLookup;
import com.gzc.just.play.last.war.sceneserver.move.astar.NavMapManager;
import com.gzc.just.play.last.war.sceneserver.process.BattleBroadcastAccess;
import com.gzc.just.play.last.war.sceneserver.process.BattleEntryAppService;
import com.gzc.just.play.last.war.sceneserver.process.BattlePhaseTickSink;
import com.gzc.just.play.last.war.sceneserver.process.BattleService;
import com.gzc.just.play.last.war.sceneserver.process.BattleServiceAccess;
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.process.PassiveSkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.process.PassiveSkillConfigStore;
import com.gzc.just.play.last.war.sceneserver.process.PassiveSkillConfigStoreImpl;
import com.gzc.just.play.last.war.sceneserver.process.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.process.UserNetSnapshotLookup;

/**
 * 进程级单例的编译期转发模块：把 {@link ProcessSingletonSeed} 的具名字段逐条暴露给 DI 图。
 *
 * <p>SHALL NOT 出现第二套单例入口、SHALL NOT 在装配期回填字段；
 * 集合由启动壳构造期一次性传入，编译期即可校验绑定完整性。
 * 批次 8 各模块接入图后，可逐步把字段改为由图的 {@code @Inject} 构造直接提供。
 */
@Module
public final class ProcessSingletonModule {

    private ProcessSingletonModule() {
    }

    @Provides
    @Singleton
    static NavMapManager provideNavMapManager(ProcessSingletonSeed seed) {
        return seed.getNavMapManager();
    }

    @Provides
    @Singleton
    static GuideHurtBuildConfigManager provideGuideHurtBuildConfig(ProcessSingletonSeed seed) {
        return seed.getGuideHurtBuildConfig();
    }

    @Provides
    @Singleton
    static MapObjConfigManager provideMapObjConfig(ProcessSingletonSeed seed) {
        return seed.getMapObjConfig();
    }

    @Provides
    @Singleton
    static AltarBornNpcConfigManager provideAltarBornNpcConfig(ProcessSingletonSeed seed) {
        return seed.getAltarBornNpcConfig();
    }

    @Provides
    @Singleton
    static CommonWildMonsterConfigManager provideCommonWildMonsterConfig(ProcessSingletonSeed seed) {
        return seed.getCommonWildMonsterConfig();
    }

    @Provides
    @Singleton
    static GuideBornNpcConfigManager provideGuideBornNpcConfig(ProcessSingletonSeed seed) {
        return seed.getGuideBornNpcConfig();
    }

    @Provides
    @Singleton
    static RobotAiConfigManager provideRobotAiConfig(ProcessSingletonSeed seed) {
        return seed.getRobotAiConfig();
    }

    @Provides
    @Singleton
    static PassiveSkillConfigManager providePassiveSkillConfig(ProcessSingletonSeed seed) {
        return seed.getPassiveSkillConfig();
    }

    /** 绑定被动技能 / 被动效果配置表存储，供管理器按 copy-on-write 访问。 */
    @Provides
    @Singleton
    static PassiveSkillConfigStore providePassiveSkillConfigStore() {
        return new PassiveSkillConfigStoreImpl();
    }

    @Provides
    @Singleton
    static SkillConfigManager provideSkillConfig(ProcessSingletonSeed seed) {
        return seed.getSkillConfig();
    }

    @Provides
    @Singleton
    static UnitConfigManager provideUnitConfig(ProcessSingletonSeed seed) {
        return seed.getUnitConfig();
    }

    @Provides
    @Singleton
    static EnhancedBattleSessionManager provideEnhancedBattleSessionManager(ProcessSingletonSeed seed) {
        return seed.getEnhancedBattleSessionManager();
    }

    @Provides
    @Singleton
    static BattleFinishProtectConfig provideProtectConfig(ProcessSingletonSeed seed) {
        return seed.getProtectConfig();
    }

    @Provides
    @Singleton
    static MapBaseConfigManager provideMapBaseConfig(ProcessSingletonSeed seed) {
        return seed.getMapBaseConfig();
    }

    @Provides
    @Singleton
    static BattleService provideBattleService(ProcessSingletonSeed seed) {
        return seed.getBattleService();
    }

    @Provides
    @Singleton
    static BattlePhaseTickSink provideBattlePhaseTickSink(BattleService battleService) {
        return battleService;
    }

    /** 绑定战斗编排入口窄接口到进程级 service，供战斗内持有者消除跨族引用。 */
    @Provides
    @Singleton
    static BattleServiceAccess provideBattleServiceAccess(BattleService battleService) {
        return battleService;
    }
    @Provides
    @Singleton
    static BattleEntryAppService provideBattleEntryAppService(ProcessSingletonSeed seed) {
        return seed.getBattleEntryAppService();
    }

    @Provides
    @Singleton
    static GateServerManager provideGateServerManager(ProcessSingletonSeed seed) {
        return seed.getGateServerManager();
    }

    /**
     * 提供场景服进程全局 actor（由图构造，SHALL NOT 交给 Spring 容器扫描）。
     *
     * @return 进程级单例全局 actor
     */
    @Provides
    @Singleton
    static SceneGlobalActorRuntime provideGlobalActor() {
        return new SceneGlobalActorRuntime();
    }

    @Provides
    @Singleton
    static SceneFunctionSwitchManager provideFunctionSwitch(ProcessSingletonSeed seed) {
        return seed.getFunctionSwitch();
    }

    /** 绑定导航地图只读查询窄接口到进程级管理器，避免战斗内持有者跨族引用实现类型。 */
    @Provides
    @Singleton
    static NavMapLookup provideNavMapLookup(NavMapManager manager) {
        return manager;
    }

    /** 绑定 Gate 索引只读查询窄接口到进程级管理器。 */
    @Provides
    @Singleton
    static GateServerLookup provideGateServerLookup(GateServerManager manager) {
        return manager;
    }

    /** 绑定场景功能开关只读查询窄接口到进程级管理器。 */
    @Provides
    @Singleton
    static SceneFunctionSwitchLookup provideSceneFunctionSwitchLookup(SceneFunctionSwitchManager manager) {
        return manager;
    }

    /** 绑定技能配置查询窄接口到进程级管理器。 */
    @Provides
    @Singleton
    static SkillConfigLookup provideSkillConfigLookup(SkillConfigManager manager) {
        return manager;
    }

    /** 绑定单位配置查询窄接口到进程级管理器。 */
    @Provides
    @Singleton
    static UnitConfigLookup provideUnitConfigLookup(UnitConfigManager manager) {
        return manager;
    }

    /** 绑定用户网络快照查询窄接口到进程级会话管理器。 */
    @Provides
    @Singleton
    static UserNetSnapshotLookup provideUserNetSnapshotLookup(EnhancedBattleSessionManager manager) {
        return manager;
    }

    /** 绑定战斗广播出口窄接口到进程级会话管理器。 */
    @Provides
    @Singleton
    static BattleBroadcastAccess provideBattleBroadcastAccess(EnhancedBattleSessionManager manager) {
        return manager;
    }
}
