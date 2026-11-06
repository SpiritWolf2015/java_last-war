package com.gzc.just.play.last.war.sceneserver.battle.di;

import javax.inject.Singleton;

import dagger.Module;
import dagger.Provides;
import org.springframework.lang.Nullable;

import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.battle.action.BattleSpecialActionAppService;
import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleCombatAppService;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleEntryAppService;
import com.gzc.just.play.last.war.sceneserver.battle.goods.BattleGoodsService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.move.NavigationService;
import com.gzc.just.play.last.war.sceneserver.battle.phase.BattlePhaseAppService;
import com.gzc.just.play.last.war.sceneserver.battle.recovery.BattleRecoveryAppService;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import com.gzc.just.play.last.war.sceneserver.config.AltarBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.BattleFinishProtectConfig;
import com.gzc.just.play.last.war.sceneserver.config.CommonWildMonsterConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideHurtBuildConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapBaseConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapObjConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.move.astar.NavMapManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfigManager;

/**
 * Spring 到战斗对象图的显式桥接模块。
 *
 * <p>进程级单例仍只由 Spring 容器持有（对齐 A2），本模块把它们逐条暴露给编译期 DI 图，
 * 战斗级 service 需要时按类型注入，SHALL NOT 出现第二套单例入口。
 *
 * <p>构造注入的 10 个进程级单例在工厂实例化时即就绪；4 个 setter 注入的单例
 * （{@code EnhancedBattleSessionManager} 与工厂存在构造器循环，故走 setter）在
 * Spring 生命周期稍后填充，允许为 null：现阶段的 provider 是实例方法，
 * 每次注入时读取最新字段值，填充与否不影响根组件构建。
 */
@Module
public final class SpringBridgeModule {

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

    @Nullable
    private NavigationService navigationService;

    @Nullable
    private EnhancedBattleSessionManager enhancedBattleSessionManager;

    @Nullable
    private BattleFinishProtectConfig protectConfig;

    @Nullable
    private MapBaseConfigManager mapBaseConfig;

    /** 战斗消息编排所需的进程级服务，由工厂在 Spring 装配期以 setter 注入（F-A 方案 B）。 */
    private BattleService battleService;

    private BattleGoodsService battleGoodsService;

    private BattleRecoveryAppService battleRecoveryAppService;

    private BattleSpecialActionAppService battleSpecialActionAppService;

    private BattleCombatAppService battleCombatAppService;

    private BattleEntryAppService battleEntryAppService;

    private BattlePhaseAppService battlePhaseAppService;

    private GateServerManager gateServerManager;

    /**
     * @param navMapManager 导航地图管理器
     * @param guideHurtBuildConfig 引导建筑受击配置
     * @param mapObjConfig 地图物件配置
     * @param altarBornNpcConfig 祭坛出生 NPC 配置
     * @param commonWildMonsterConfig 野怪配置
     * @param guideBornNpcConfig 引导出生 NPC 配置
     * @param robotAiConfig 机器人 AI 配置
     * @param passiveSkillConfig 被动技能配置
     * @param skillConfig 技能配置
     * @param unitConfig 单位配置
     */
    public SpringBridgeModule(NavMapManager navMapManager,
        GuideHurtBuildConfigManager guideHurtBuildConfig,
        MapObjConfigManager mapObjConfig,
        AltarBornNpcConfigManager altarBornNpcConfig,
        CommonWildMonsterConfigManager commonWildMonsterConfig,
        GuideBornNpcConfigManager guideBornNpcConfig,
        RobotAiConfigManager robotAiConfig,
        PassiveSkillConfigManager passiveSkillConfig,
        SkillConfigManager skillConfig,
        UnitConfigManager unitConfig) {
        this.navMapManager = navMapManager;
        this.guideHurtBuildConfig = guideHurtBuildConfig;
        this.mapObjConfig = mapObjConfig;
        this.altarBornNpcConfig = altarBornNpcConfig;
        this.commonWildMonsterConfig = commonWildMonsterConfig;
        this.guideBornNpcConfig = guideBornNpcConfig;
        this.robotAiConfig = robotAiConfig;
        this.passiveSkillConfig = passiveSkillConfig;
        this.skillConfig = skillConfig;
        this.unitConfig = unitConfig;
    }

    public void setNavigationService(@Nullable NavigationService navigationService) {
        this.navigationService = navigationService;
    }

    public void setEnhancedBattleSessionManager(@Nullable EnhancedBattleSessionManager enhancedBattleSessionManager) {
        this.enhancedBattleSessionManager = enhancedBattleSessionManager;
    }

    public void setProtectConfig(@Nullable BattleFinishProtectConfig protectConfig) {
        this.protectConfig = protectConfig;
    }

    public void setMapBaseConfig(@Nullable MapBaseConfigManager mapBaseConfig) {
        this.mapBaseConfig = mapBaseConfig;
    }

    public void setBattleService(BattleService battleService) {
        this.battleService = battleService;
    }

    public void setBattleGoodsService(BattleGoodsService battleGoodsService) {
        this.battleGoodsService = battleGoodsService;
    }

    public void setBattleRecoveryAppService(BattleRecoveryAppService battleRecoveryAppService) {
        this.battleRecoveryAppService = battleRecoveryAppService;
    }

    public void setBattleSpecialActionAppService(BattleSpecialActionAppService battleSpecialActionAppService) {
        this.battleSpecialActionAppService = battleSpecialActionAppService;
    }

    public void setBattleCombatAppService(BattleCombatAppService battleCombatAppService) {
        this.battleCombatAppService = battleCombatAppService;
    }

    public void setBattleEntryAppService(BattleEntryAppService battleEntryAppService) {
        this.battleEntryAppService = battleEntryAppService;
    }

    public void setBattlePhaseAppService(BattlePhaseAppService battlePhaseAppService) {
        this.battlePhaseAppService = battlePhaseAppService;
    }

    public void setGateServerManager(GateServerManager gateServerManager) {
        this.gateServerManager = gateServerManager;
    }

    @Provides
    @Singleton
    public NavMapManager provideNavMapManager() {
        return navMapManager;
    }

    @Provides
    @Singleton
    public GuideHurtBuildConfigManager provideGuideHurtBuildConfig() {
        return guideHurtBuildConfig;
    }

    @Provides
    @Singleton
    public MapObjConfigManager provideMapObjConfig() {
        return mapObjConfig;
    }

    @Provides
    @Singleton
    public AltarBornNpcConfigManager provideAltarBornNpcConfig() {
        return altarBornNpcConfig;
    }

    @Provides
    @Singleton
    public CommonWildMonsterConfigManager provideCommonWildMonsterConfig() {
        return commonWildMonsterConfig;
    }

    @Provides
    @Singleton
    public GuideBornNpcConfigManager provideGuideBornNpcConfig() {
        return guideBornNpcConfig;
    }

    @Provides
    @Singleton
    public RobotAiConfigManager provideRobotAiConfig() {
        return robotAiConfig;
    }

    @Provides
    @Singleton
    public PassiveSkillConfigManager providePassiveSkillConfig() {
        return passiveSkillConfig;
    }

    @Provides
    @Singleton
    public SkillConfigManager provideSkillConfig() {
        return skillConfig;
    }

    @Provides
    @Singleton
    public UnitConfigManager provideUnitConfig() {
        return unitConfig;
    }

    @Provides
    @Singleton
    @Nullable
    public NavigationService provideNavigationService() {
        return navigationService;
    }

    @Provides
    @Singleton
    public EnhancedBattleSessionManager provideEnhancedBattleSessionManager() {
        return enhancedBattleSessionManager;
    }

    @Provides
    @Singleton
    @Nullable
    public BattleFinishProtectConfig provideProtectConfig() {
        return protectConfig;
    }

    @Provides
    @Singleton
    @Nullable
    public MapBaseConfigManager provideMapBaseConfig() {
        return mapBaseConfig;
    }

    @Provides
    @Singleton
    public BattleService provideBattleService() {
        return battleService;
    }

    @Provides
    @Singleton
    public BattleGoodsService provideBattleGoodsService() {
        return battleGoodsService;
    }

    @Provides
    @Singleton
    public BattleRecoveryAppService provideBattleRecoveryAppService() {
        return battleRecoveryAppService;
    }

    @Provides
    @Singleton
    public BattleSpecialActionAppService provideBattleSpecialActionAppService() {
        return battleSpecialActionAppService;
    }

    @Provides
    @Singleton
    public BattleCombatAppService provideBattleCombatAppService() {
        return battleCombatAppService;
    }

    @Provides
    @Singleton
    public BattleEntryAppService provideBattleEntryAppService() {
        return battleEntryAppService;
    }

    @Provides
    @Singleton
    public BattlePhaseAppService provideBattlePhaseAppService() {
        return battlePhaseAppService;
    }

    @Provides
    @Singleton
    public GateServerManager provideGateServerManager() {
        return gateServerManager;
    }
}
