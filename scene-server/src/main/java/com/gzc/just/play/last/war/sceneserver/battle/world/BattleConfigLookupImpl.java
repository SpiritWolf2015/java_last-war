package com.gzc.just.play.last.war.sceneserver.battle.world;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.di.ProcessConfigSource;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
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
 * 配置查询能力的 L0 承载者：只持有本场具名配置源，不持有任何战斗运行态。
 *
 * <p>阶段 A 第三批：{@link BattleConfigLookup} 的 10 个方法全部是进程级配置的只读访问，
 * 这些配置管理器已由 {@code ProcessSingletonModule} 在编译期图里提供，因此本类
 * SHALL NOT 依赖战斗根对象或任何战斗级 service。
 *
 * <p>收官批：10 个具体配置管理器字段 / 构造参数收敛为 1 个无契约
 * {@link ProcessConfigSource}，getter 与装配期 setter 逐字等价地委托，
 * 调用面与测试回填语义不变；配置源由 {@code @BattleScope} 图按场提供同一实例。
 */
@BattleScope
public class BattleConfigLookupImpl implements BattleConfigLookup, InBattleService {

    /** 本场唯一的具名配置源，由编译期图注入。 */
    private final ProcessConfigSource source;

    /**
     * 由编译期图一次性注入本场配置源。
     *
     * @param source 本场具名配置源
     */
    @Inject
    public BattleConfigLookupImpl(ProcessConfigSource source) {
        this.source = source;
    }

    @Override
    public UnitConfigManager getUnitConfig() {
        return source.getUnitConfig();
    }

    public void setUnitConfig(UnitConfigManager unitConfig) {
        source.setUnitConfig(unitConfig);
    }

    @Override
    public SkillConfigManager getSkillConfig() {
        return source.getSkillConfig();
    }

    public void setSkillConfig(SkillConfigManager skillConfig) {
        source.setSkillConfig(skillConfig);
    }

    @Override
    public RobotAiConfigManager getRobotAiConfig() {
        return source.getRobotAiConfig();
    }

    public void setRobotAiConfig(RobotAiConfigManager robotAiConfig) {
        source.setRobotAiConfig(robotAiConfig);
    }

    @Override
    public PassiveSkillConfigManager getPassiveSkillConfig() {
        return source.getPassiveSkillConfig();
    }

    public void setPassiveSkillConfig(PassiveSkillConfigManager passiveSkillConfig) {
        source.setPassiveSkillConfig(passiveSkillConfig);
    }

    @Override
    public MapObjConfigManager getMapObjConfig() {
        return source.getMapObjConfig();
    }

    public void setMapObjConfig(MapObjConfigManager mapObjConfig) {
        source.setMapObjConfig(mapObjConfig);
    }

    @Override
    public AltarBornNpcConfigManager getAltarBornNpcConfig() {
        return source.getAltarBornNpcConfig();
    }

    public void setAltarBornNpcConfig(AltarBornNpcConfigManager altarBornNpcConfig) {
        source.setAltarBornNpcConfig(altarBornNpcConfig);
    }

    @Override
    public CommonWildMonsterConfigManager getCommonWildMonsterConfig() {
        return source.getCommonWildMonsterConfig();
    }

    public void setCommonWildMonsterConfig(CommonWildMonsterConfigManager commonWildMonsterConfig) {
        source.setCommonWildMonsterConfig(commonWildMonsterConfig);
    }

    @Override
    public GuideHurtBuildConfigManager getGuideHurtBuildConfig() {
        return source.getGuideHurtBuildConfig();
    }

    public void setGuideHurtBuildConfig(GuideHurtBuildConfigManager guideHurtBuildConfig) {
        source.setGuideHurtBuildConfig(guideHurtBuildConfig);
    }

    @Override
    public GuideBornNpcConfigManager getGuideBornNpcConfig() {
        return source.getGuideBornNpcConfig();
    }

    public void setGuideBornNpcConfig(GuideBornNpcConfigManager guideBornNpcConfig) {
        source.setGuideBornNpcConfig(guideBornNpcConfig);
    }

    @Override
    public MapBaseConfigManager getMapBaseConfig() {
        return source.getMapBaseConfig();
    }

    public void setMapBaseConfig(MapBaseConfigManager mapBaseConfig) {
        source.setMapBaseConfig(mapBaseConfig);
    }
}
