package com.gzc.just.play.last.war.sceneserver.battle.world;

import javax.inject.Inject;

import lombok.Getter;
import lombok.Setter;

import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.config.AltarBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.CommonWildMonsterConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideHurtBuildConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapBaseConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapObjConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfigManager;

/**
 * 配置查询能力的 L0 承载者：只读持有进程级配置管理器，不持有任何战斗运行态。
 *
 * <p>阶段 A 第三批：{@link BattleConfigLookup} 的 10 个方法全部是进程级配置的只读访问，
 * 这些配置管理器已由 {@code ProcessSingletonModule} 在编译期图里提供，因此本类
 * SHALL NOT 依赖战斗根对象或任何战斗级 service。Lombok {@code @Getter} 生成与接口
 * 一一对应的访问器，源码零手写方法。
 *
 * <p>与 {@code BattleSession} 取到的是同一批进程级单例实例，行为逐字等价，
 * 不产生状态分裂。
 */
@Getter
@Setter
@BattleScope
public class BattleConfigLookupImpl implements BattleConfigLookup, InBattleService {

    private UnitConfigManager unitConfig;

    private SkillConfigManager skillConfig;

    private RobotAiConfigManager robotAiConfig;

    private PassiveSkillConfigManager passiveSkillConfig;

    private MapObjConfigManager mapObjConfig;

    private AltarBornNpcConfigManager altarBornNpcConfig;

    private CommonWildMonsterConfigManager commonWildMonsterConfig;

    private GuideHurtBuildConfigManager guideHurtBuildConfig;

    private GuideBornNpcConfigManager guideBornNpcConfig;

    private MapBaseConfigManager mapBaseConfig;

    /**
     * 由编译期图一次性注入全部进程级配置管理器。
     *
     * @param unitConfig 单位配置
     * @param skillConfig 技能配置
     * @param robotAiConfig 机器人 AI 配置
     * @param passiveSkillConfig 被动技能配置
     * @param mapObjConfig 地图物件配置
     * @param altarBornNpcConfig 祭坛出生 NPC 配置
     * @param commonWildMonsterConfig 通用野怪配置
     * @param guideHurtBuildConfig 引导战受击建筑配置
     * @param guideBornNpcConfig 引导战出生 NPC 配置
     * @param mapBaseConfig 地图基础配置
     */
    @Inject
    public BattleConfigLookupImpl(UnitConfigManager unitConfig, SkillConfigManager skillConfig,
        RobotAiConfigManager robotAiConfig, PassiveSkillConfigManager passiveSkillConfig,
        MapObjConfigManager mapObjConfig, AltarBornNpcConfigManager altarBornNpcConfig,
        CommonWildMonsterConfigManager commonWildMonsterConfig,
        GuideHurtBuildConfigManager guideHurtBuildConfig, GuideBornNpcConfigManager guideBornNpcConfig,
        MapBaseConfigManager mapBaseConfig) {
        this.unitConfig = unitConfig;
        this.skillConfig = skillConfig;
        this.robotAiConfig = robotAiConfig;
        this.passiveSkillConfig = passiveSkillConfig;
        this.mapObjConfig = mapObjConfig;
        this.altarBornNpcConfig = altarBornNpcConfig;
        this.commonWildMonsterConfig = commonWildMonsterConfig;
        this.guideHurtBuildConfig = guideHurtBuildConfig;
        this.guideBornNpcConfig = guideBornNpcConfig;
        this.mapBaseConfig = mapBaseConfig;
    }
}
