package com.gzc.just.play.last.war.sceneserver.battle.di;

import dagger.Module;
import dagger.Provides;

import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.effect.factory.BattleEffectFactory;
import com.gzc.just.play.last.war.sceneserver.skill.factory.BattleSkillFactory;

/**
 * 战斗能力底座（L0）的编译期装配：把无反向依赖的叶子对象与窄接口纳入战斗组件图。
 *
 * <p>阶段 A 第一刀：{@link UnitRegistry} 是 {@link BattleUnitLookup} 的权威实现，
 * 它只依赖进程级配置、本场入参与无状态工厂，SHALL NOT 依赖战斗根对象或任何战斗级
 * service。把这条边放进编译期图后，Dagger 才能检出「实现者 ↔ 根对象」的环。
 *
 * <p>真红依据：若 {@code provideUnitRegistry} 的参数里出现 {@code BattleSession}
 * 或任何以窄接口为构造参数的 service，图立即变成
 * 「BattleSession → UnitRegistry → BattleSession」，编译期报
 * {@code [Dagger/DependencyCycle]}。
 */
@Module
public final class BattleContextModule {

    /** 无状态效果工厂：per-battle 作用域内复用，不持有任何战斗运行态。 */
    @Provides
    @BattleScope
    BattleEffectFactory provideEffectFactory() {
        return new BattleEffectFactory();
    }

    /** 技能工厂只依赖效果工厂，同属 L0 叶子层。 */
    @Provides
    @BattleScope
    BattleSkillFactory provideSkillFactory(BattleEffectFactory effectFactory) {
        return new BattleSkillFactory(effectFactory);
    }

    /**
     * 单位注册表（{@code BattleUnitLookup} 的 L0 实现）由图提供，运行时装配不再自行 new。
     *
     * @param skillConfig 进程级技能配置
     * @param seed 本场战斗入参
     * @param skillFactory 技能运行时工厂
     * @return 本场战斗唯一的单位注册表
     */
    @Provides
    @BattleScope
    UnitRegistry provideUnitRegistry(SkillConfigManager skillConfig, BattleSeed seed,
        BattleSkillFactory skillFactory) {
        return new UnitRegistry(skillConfig, new BattleIdSupplier(seed), skillFactory);
    }

    /** 把只读单位查询窄接口绑定到 L0 权威实现，使窄接口成为编译期图里的真实节点。 */
    @Provides
    @BattleScope
    BattleUnitLookup provideUnitLookup(UnitRegistry unitRegistry) {
        return unitRegistry;
    }
}
