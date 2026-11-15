package com.gzc.just.play.last.war.sceneserver.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 场景服配置管理器的显式 bean 清单（8.2c-8b-1c-B-2）。
 *
 * <p>14 个 {@code config} 包配置管理器的 {@code @Component} 已清除，改由本配置类显式构造；
 * 字段上的 {@code @Value} / {@code @Autowired} / {@code @PostConstruct} 仍由 Spring 对
 * {@code @Bean} 返回对象处理，SHALL NOT 引入双轨入口。两个带历史显式 bean 名的类沿用原名，
 * 避免按名查找失效；14 个类均无 {@code @Conditional} / {@code @Profile}。
 */
@Configuration
public class SceneConfigManagerConfiguration {

    /** 构造 AltarBornNpcConfigManager。 */
    @Bean
    public AltarBornNpcConfigManager altarBornNpcConfigManager() {
        return new AltarBornNpcConfigManager();
    }

    /** 构造 BattleFinishProtectConfig。 */
    @Bean("battleFinishProtectConfig")
    public BattleFinishProtectConfig battleFinishProtectConfig() {
        return new BattleFinishProtectConfig();
    }

    /** 构造 BattlePhaseDurationConfig。 */
    @Bean("battlePhaseDurationConfig")
    public BattlePhaseDurationConfig battlePhaseDurationConfig() {
        return new BattlePhaseDurationConfig();
    }

    /** 构造 CommonWildMonsterConfigManager。 */
    @Bean
    public CommonWildMonsterConfigManager commonWildMonsterConfigManager() {
        return new CommonWildMonsterConfigManager();
    }

    /** 构造 GuideBornNpcConfigManager。 */
    @Bean
    public GuideBornNpcConfigManager guideBornNpcConfigManager() {
        return new GuideBornNpcConfigManager();
    }

    /** 构造 GuideHurtBuildConfigManager。 */
    @Bean
    public GuideHurtBuildConfigManager guideHurtBuildConfigManager() {
        return new GuideHurtBuildConfigManager();
    }

    /** 构造 HeroBirthConfigManager。 */
    @Bean
    public HeroBirthConfigManager heroBirthConfigManager() {
        return new HeroBirthConfigManager();
    }

    /** 构造 MapBaseConfigManager。 */
    @Bean
    public MapBaseConfigManager mapBaseConfigManager() {
        return new MapBaseConfigManager();
    }

    /** 构造 MapObjConfigManager。 */
    @Bean
    public MapObjConfigManager mapObjConfigManager() {
        return new MapObjConfigManager();
    }

    /** 构造 ShopConfigManager。 */
    @Bean
    public ShopConfigManager shopConfigManager() {
        return new ShopConfigManager();
    }

    /** 构造 SkillConfigManager。 */
    @Bean
    public SkillConfigManager skillConfigManager() {
        return new SkillConfigManager();
    }

    /** 构造 SsLocalCfgManager。 */
    @Bean
    public SsLocalCfgManager ssLocalCfgManager() {
        return new SsLocalCfgManager();
    }

    /** 构造 UnitConfigManager。 */
    @Bean
    public UnitConfigManager unitConfigManager() {
        return new UnitConfigManager();
    }

    /** 构造 UserHeroConfigManager。 */
    @Bean
    public UserHeroConfigManager userHeroConfigManager() {
        return new UserHeroConfigManager();
    }
}
