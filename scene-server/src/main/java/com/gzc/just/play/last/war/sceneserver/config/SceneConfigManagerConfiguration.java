package com.gzc.just.play.last.war.sceneserver.config;

import com.gzc.just.play.last.war.common.config.cs.ConfigPayloadCodec;

/**
 * 场景服配置管理器的显式 bean 清单（8.2c-8b-1c-B-2）。
 *
 * <p>14 个 {@code config} 包配置管理器由本配置类显式构造；其中 3 个依赖
 * {@code ConfigPayloadCodec} 的类由工厂方法按参数构造注入，字段上 SHALL NOT 残留
 * {@code @Inject}。生命周期回调已收敛为装配入口显式调用，两个历史显式 bean 名沿用原名。
 */
public class SceneConfigManagerConfiguration {

    /** 构造 AltarBornNpcConfigManager。 */
    public AltarBornNpcConfigManager altarBornNpcConfigManager() {
        return new AltarBornNpcConfigManager();
    }

    /** 构造 BattleFinishProtectConfig。 */
    public BattleFinishProtectConfig battleFinishProtectConfig() {
        return new BattleFinishProtectConfig();
    }

    /** 构造 BattlePhaseDurationConfig。 */
    public BattlePhaseDurationConfig battlePhaseDurationConfig() {
        return new BattlePhaseDurationConfig();
    }

    /** 构造 CommonWildMonsterConfigManager。 */
    public CommonWildMonsterConfigManager commonWildMonsterConfigManager() {
        return new CommonWildMonsterConfigManager();
    }

    /** 构造 GuideBornNpcConfigManager。 */
    public GuideBornNpcConfigManager guideBornNpcConfigManager() {
        return new GuideBornNpcConfigManager();
    }

    /** 构造 GuideHurtBuildConfigManager。 */
    public GuideHurtBuildConfigManager guideHurtBuildConfigManager() {
        return new GuideHurtBuildConfigManager();
    }

    /** 构造 HeroBirthConfigManager。 */
    public HeroBirthConfigManager heroBirthConfigManager() {
        return new HeroBirthConfigManager();
    }

    /** 构造 MapBaseConfigManager。 */
    public MapBaseConfigManager mapBaseConfigManager() {
        return new MapBaseConfigManager();
    }

    /** 构造 MapObjConfigManager。 */
    public MapObjConfigManager mapObjConfigManager() {
        return new MapObjConfigManager();
    }

    /** 构造 ShopConfigManager。 */
    public ShopConfigManager shopConfigManager(ConfigPayloadCodec configPayloadCodec) {
        return new ShopConfigManager(configPayloadCodec);
    }

    /** 构造 SkillConfigManager。 */
    public SkillConfigManager skillConfigManager(ConfigPayloadCodec configPayloadCodec) {
        return new SkillConfigManager(configPayloadCodec);
    }

    /** 构造 SsLocalCfgManager。 */
    public SsLocalCfgManager ssLocalCfgManager() {
        return new SsLocalCfgManager();
    }

    /** 构造 UnitConfigManager。 */
    public UnitConfigManager unitConfigManager(ConfigPayloadCodec configPayloadCodec) {
        return new UnitConfigManager(configPayloadCodec);
    }

    /** 构造 UserHeroConfigManager。 */
    public UserHeroConfigManager userHeroConfigManager() {
        return new UserHeroConfigManager();
    }
}
