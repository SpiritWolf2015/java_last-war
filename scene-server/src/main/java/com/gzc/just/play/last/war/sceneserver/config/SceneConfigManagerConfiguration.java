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

    private final SceneConfigManagerComponent component = SceneConfigManagerComponent.create();

    /** 构造 AltarBornNpcConfigManager。 */
    public AltarBornNpcConfigManager altarBornNpcConfigManager() {
        return component.altarBornNpcConfigManager();
    }

    /** 构造 BattleFinishProtectConfig。 */
    public BattleFinishProtectConfig battleFinishProtectConfig() {
        return component.battleFinishProtectConfig();
    }

    /** 构造 BattlePhaseDurationConfig。 */
    public BattlePhaseDurationConfig battlePhaseDurationConfig() {
        return component.battlePhaseDurationConfig();
    }

    /** 构造 CommonWildMonsterConfigManager。 */
    public CommonWildMonsterConfigManager commonWildMonsterConfigManager() {
        return component.commonWildMonsterConfigManager();
    }

    /** 构造 GuideBornNpcConfigManager。 */
    public GuideBornNpcConfigManager guideBornNpcConfigManager() {
        return component.guideBornNpcConfigManager();
    }

    /** 构造 GuideHurtBuildConfigManager。 */
    public GuideHurtBuildConfigManager guideHurtBuildConfigManager() {
        return component.guideHurtBuildConfigManager();
    }

    /** 构造 HeroBirthConfigManager。 */
    public HeroBirthConfigManager heroBirthConfigManager() {
        return component.heroBirthConfigManager();
    }

    /** 构造 MapBaseConfigManager。 */
    public MapBaseConfigManager mapBaseConfigManager() {
        return component.mapBaseConfigManager();
    }

    /** 构造 MapObjConfigManager。 */
    public MapObjConfigManager mapObjConfigManager() {
        return component.mapObjConfigManager();
    }

    /** 构造 ShopConfigManager。 */
    public ShopConfigManager shopConfigManager(ConfigPayloadCodec configPayloadCodec) {
        ShopConfigManager manager = component.shopConfigManager();
        manager.configureCodec(configPayloadCodec);
        return manager;
    }

    /** 构造 SkillConfigManager。 */
    public SkillConfigManager skillConfigManager(ConfigPayloadCodec configPayloadCodec) {
        SkillConfigManager manager = component.skillConfigManager();
        manager.configureCodec(configPayloadCodec);
        return manager;
    }

    /** 构造 SsLocalCfgManager。 */
    public SsLocalCfgManager ssLocalCfgManager() {
        return component.ssLocalCfgManager();
    }

    /** 构造 UnitConfigManager。 */
    public UnitConfigManager unitConfigManager(ConfigPayloadCodec configPayloadCodec) {
        UnitConfigManager manager = component.unitConfigManager();
        manager.configureCodec(configPayloadCodec);
        return manager;
    }

    /** 构造 UserHeroConfigManager。 */
    public UserHeroConfigManager userHeroConfigManager() {
        return component.userHeroConfigManager();
    }
}
