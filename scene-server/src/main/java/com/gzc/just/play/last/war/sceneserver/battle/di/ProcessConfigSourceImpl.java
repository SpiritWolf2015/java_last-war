package com.gzc.just.play.last.war.sceneserver.battle.di;

import lombok.Getter;
import lombok.Setter;

import com.gzc.just.play.last.war.sceneserver.config.AltarBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.CommonWildMonsterConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideHurtBuildConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapBaseConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapObjConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.process.PassiveSkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.process.RobotAiConfigManager;

/**
 * 本场配置源实现：构造期从 {@link ProcessSingletonSeed} 一次性取值，
 * Lombok {@code @Getter @Setter} 生成与 {@link ProcessConfigSource} 一一对应的
 * 具名访问器，供装配期按场回填，SHALL NOT 跨战斗共享可变状态。
 */
@Getter
@Setter
public class ProcessConfigSourceImpl implements ProcessConfigSource {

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

    /** 从进程级单例集合一次性取齐本场配置源。 */
    public ProcessConfigSourceImpl(ProcessSingletonSeed seed) {
        this.unitConfig = seed.getUnitConfig();
        this.skillConfig = seed.getSkillConfig();
        this.robotAiConfig = seed.getRobotAiConfig();
        this.passiveSkillConfig = seed.getPassiveSkillConfig();
        this.mapObjConfig = seed.getMapObjConfig();
        this.altarBornNpcConfig = seed.getAltarBornNpcConfig();
        this.commonWildMonsterConfig = seed.getCommonWildMonsterConfig();
        this.guideHurtBuildConfig = seed.getGuideHurtBuildConfig();
        this.guideBornNpcConfig = seed.getGuideBornNpcConfig();
        this.mapBaseConfig = seed.getMapBaseConfig();
    }
}
