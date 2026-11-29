package com.gzc.just.play.last.war.sceneserver.battle.di;

import dagger.Module;
import dagger.Provides;

import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerRuntimeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.effect.factory.BattleEffectFactory;
import com.gzc.just.play.last.war.sceneserver.skill.factory.BattleSkillFactory;

/**
 * 战斗能力底座（L0）的编译期装配：把无反向依赖的叶子对象与窄接口纳入战斗组件图。
 *
 * <p>第一批：{@link UnitRegistry} 是 {@link BattleUnitLookup} 的权威实现，
 * 只依赖进程级配置、本场入参与无状态工厂，SHALL NOT 依赖战斗根对象或任何战斗级 service。
 *
 * <p>第二批：{@link BattlePlayerRuntimeService}（30 个战斗级 service 之一）由图提供，
 * {@link BattlePlayerLookup} 绑定到它持有的 {@code PlayerRegistry}。这样窄接口与 service
 * 都成为编译期图里的真实节点，且绑定返回的玩家注册表与运行时装配用的是同一实例。
 *
 * <p>真红依据：若任一 provider 的参数里出现 {@code BattleSession} 或任何战斗级 service，
 * 图立即形成「BattleSession → L0/service → BattleSession」，编译期报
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

    /**
     * 玩家运行态服务由图提供，运行时装配不再自行 new 它。
     *
     * @return 本场战斗唯一的玩家运行态服务
     */
    @Provides
    @BattleScope
    BattlePlayerRuntimeService providePlayerRuntimeService() {
        return new BattlePlayerRuntimeService();
    }

    /** 把只读玩家查询窄接口绑定到 service 持有的权威实现，保证与运行时同一实例。 */
    @Provides
    @BattleScope
    BattlePlayerLookup providePlayerLookup(BattlePlayerRuntimeService playerRuntimeService) {
        return playerRuntimeService.getPlayerRegistry();
    }
}
