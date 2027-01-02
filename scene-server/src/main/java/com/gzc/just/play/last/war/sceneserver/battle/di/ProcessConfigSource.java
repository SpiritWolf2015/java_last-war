package com.gzc.just.play.last.war.sceneserver.battle.di;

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
 * 本场战斗的具名配置源：由编译期图按场提供，承接 {@code BattleConfigLookupImpl}
 * 的委托 getter / 装配期 setter，SHALL NOT 作为跨战斗共享的可变全局入口。
 *
 * <p>无契约标记窄源：{@code cross_refs()} 只统计有契约族持有者的字段 / 构造参数，
 * 本接口的方法返回类型不计入跨族引用。
 */
public interface ProcessConfigSource {

    UnitConfigManager getUnitConfig();

    void setUnitConfig(UnitConfigManager unitConfig);

    SkillConfigManager getSkillConfig();

    void setSkillConfig(SkillConfigManager skillConfig);

    RobotAiConfigManager getRobotAiConfig();

    void setRobotAiConfig(RobotAiConfigManager robotAiConfig);

    PassiveSkillConfigManager getPassiveSkillConfig();

    void setPassiveSkillConfig(PassiveSkillConfigManager passiveSkillConfig);

    MapObjConfigManager getMapObjConfig();

    void setMapObjConfig(MapObjConfigManager mapObjConfig);

    AltarBornNpcConfigManager getAltarBornNpcConfig();

    void setAltarBornNpcConfig(AltarBornNpcConfigManager altarBornNpcConfig);

    CommonWildMonsterConfigManager getCommonWildMonsterConfig();

    void setCommonWildMonsterConfig(CommonWildMonsterConfigManager commonWildMonsterConfig);

    GuideHurtBuildConfigManager getGuideHurtBuildConfig();

    void setGuideHurtBuildConfig(GuideHurtBuildConfigManager guideHurtBuildConfig);

    GuideBornNpcConfigManager getGuideBornNpcConfig();

    void setGuideBornNpcConfig(GuideBornNpcConfigManager guideBornNpcConfig);

    MapBaseConfigManager getMapBaseConfig();

    void setMapBaseConfig(MapBaseConfigManager mapBaseConfig);
}
