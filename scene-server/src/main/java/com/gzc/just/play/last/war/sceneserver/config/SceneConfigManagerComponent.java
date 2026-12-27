package com.gzc.just.play.last.war.sceneserver.config;

import javax.inject.Singleton;

import dagger.Component;

/**
 * 场景服配置管理器的编译期子图：14 个进程级配置表由 {@code @Inject} 构造器构造，
 * 显式工厂只做 provision 转发，SHALL NOT 手写 {@code new} 构造第二套实例。
 */
@Singleton
@Component
public interface SceneConfigManagerComponent {

    /** 获取由图构造的 AltarBornNpcConfigManager。 */
    AltarBornNpcConfigManager altarBornNpcConfigManager();

    /** 获取由图构造的 CommonWildMonsterConfigManager。 */
    CommonWildMonsterConfigManager commonWildMonsterConfigManager();

    /** 获取由图构造的 GuideBornNpcConfigManager。 */
    GuideBornNpcConfigManager guideBornNpcConfigManager();

    /** 获取由图构造的 GuideHurtBuildConfigManager。 */
    GuideHurtBuildConfigManager guideHurtBuildConfigManager();

    /** 获取由图构造的 HeroBirthConfigManager。 */
    HeroBirthConfigManager heroBirthConfigManager();

    /** 获取由图构造的 MapBaseConfigManager。 */
    MapBaseConfigManager mapBaseConfigManager();

    /** 获取由图构造的 MapObjConfigManager。 */
    MapObjConfigManager mapObjConfigManager();

    /** 获取由图构造的 UserHeroConfigManager。 */
    UserHeroConfigManager userHeroConfigManager();

    /** 获取由图构造的 ShopConfigManager。 */
    ShopConfigManager shopConfigManager();

    /** 获取由图构造的 SkillConfigManager。 */
    SkillConfigManager skillConfigManager();

    /** 获取由图构造的 UnitConfigManager。 */
    UnitConfigManager unitConfigManager();

    /** 获取由图构造的 SsLocalCfgManager。 */
    SsLocalCfgManager ssLocalCfgManager();

    /** 获取由图构造的 BattleFinishProtectConfig。 */
    BattleFinishProtectConfig battleFinishProtectConfig();

    /** 获取由图构造的 BattlePhaseDurationConfig。 */
    BattlePhaseDurationConfig battlePhaseDurationConfig();

    /** 由图构造的静态工厂入口。 */
    static SceneConfigManagerComponent create() {
        return DaggerSceneConfigManagerComponent.create();
    }
}
