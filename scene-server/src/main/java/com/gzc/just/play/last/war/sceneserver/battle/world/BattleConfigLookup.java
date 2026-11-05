package com.gzc.just.play.last.war.sceneserver.battle.world;

import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAiConfigManager;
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
 * 配置查询能力：只读访问进程级配置管理器。
 */
public interface BattleConfigLookup {

    UnitConfigManager getUnitConfig();

    SkillConfigManager getSkillConfig();

    RobotAiConfigManager getRobotAiConfig();

    PassiveSkillConfigManager getPassiveSkillConfig();

    MapObjConfigManager getMapObjConfig();

    AltarBornNpcConfigManager getAltarBornNpcConfig();

    CommonWildMonsterConfigManager getCommonWildMonsterConfig();

    GuideHurtBuildConfigManager getGuideHurtBuildConfig();

    GuideBornNpcConfigManager getGuideBornNpcConfig();

    MapBaseConfigManager getMapBaseConfig();
}
