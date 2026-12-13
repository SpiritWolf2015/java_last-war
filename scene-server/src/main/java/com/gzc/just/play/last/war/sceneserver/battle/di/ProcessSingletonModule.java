package com.gzc.just.play.last.war.sceneserver.battle.di;

import javax.inject.Singleton;

import dagger.Module;
import dagger.Provides;

import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleCombatAppService;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleEntryAppService;
import com.gzc.just.play.last.war.sceneserver.battle.goods.BattleGoodsService;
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
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.global.SceneGlobalActorRuntime;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.move.astar.NavMapManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfigManager;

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
    static BattleGoodsService provideBattleGoodsService(ProcessSingletonSeed seed) {
        return seed.getBattleGoodsService();
    }

    @Provides
    @Singleton
    static BattleRecoveryAppService provideBattleRecoveryAppService(ProcessSingletonSeed seed) {
        return seed.getBattleRecoveryAppService();
    }

    @Provides
    @Singleton
    static BattleSpecialActionAppService provideBattleSpecialActionAppService(ProcessSingletonSeed seed) {
        return seed.getBattleSpecialActionAppService();
    }

    @Provides
    @Singleton
    static BattleCombatAppService provideBattleCombatAppService(ProcessSingletonSeed seed) {
        return seed.getBattleCombatAppService();
    }

    @Provides
    @Singleton
    static BattleEntryAppService provideBattleEntryAppService(ProcessSingletonSeed seed) {
        return seed.getBattleEntryAppService();
    }

    @Provides
    @Singleton
    static BattlePhaseAppService provideBattlePhaseAppService(ProcessSingletonSeed seed) {
        return seed.getBattlePhaseAppService();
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
}
