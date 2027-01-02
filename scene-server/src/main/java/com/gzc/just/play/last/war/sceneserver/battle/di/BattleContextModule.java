package com.gzc.just.play.last.war.sceneserver.battle.di;

import java.util.function.LongSupplier;

import dagger.Module;
import dagger.Provides;

import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSkillMemory;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleRuntimeContext;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleRuntimeState;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitAccessFallbackService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookupImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccessImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerRuntimeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleRobotSkillMemoryAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleRobotSkillMemoryAccessImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.PlayerBindingAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.PlayerBindingTable;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;
import com.gzc.just.play.last.war.sceneserver.effect.factory.BattleEffectFactory;
import com.gzc.just.play.last.war.sceneserver.process.PlayerAiRobotAccess;
import com.gzc.just.play.last.war.sceneserver.process.PlayerRegistry;
import com.gzc.just.play.last.war.sceneserver.skill.factory.BattleSkillFactory;

/**
 * 战斗能力底座（L0）的编译期装配：把无反向依赖的叶子对象与窄接口纳入战斗组件图。
 *
 * <p>第一批：{@link UnitRegistry} 是 {@link BattleUnitLookup} 的权威实现。
 * 第二批：{@link BattlePlayerRuntimeService} 由图提供，{@link BattlePlayerLookup}
 * 绑定到它持有的 {@code PlayerRegistry}。
 * 第三批：{@link BattleConfigLookup} 绑定到新建的 L0 承载者
 * {@link BattleConfigLookupImpl}——10 个方法全是进程级配置只读访问，无战斗运行态。
 * 根对象的 provider 从「10 个具体配置管理器」收敛为依赖这一个窄接口。
 * 第四批：{@link BattleRuntimeState} 由图提供，承接战斗运行态字段。
 * 第五批：{@link BattleRuntimeContext} 由图提供（随机源与 ID 序列的 per-battle 底座），
 * {@link BattleIdentityAccess} 绑定到 {@link BattleIdentityAccessImpl}——9 个方法全部
 * 委托到 {@link BattleRuntimeState} 与 {@link BattleRuntimeContext} 两份共享叶子对象。
 * 第六批：{@link RobotSkillMemory} 由图提供，{@link BattleRobotSkillMemoryAccess}
 * 绑定到 {@link BattleRobotSkillMemoryAccessImpl}——唯一方法返回同一份状态容器。
 *
 * <p>真红依据：若任一 provider 的参数里出现 {@code BattleSession} 或任何战斗级 service，
 * 图立即形成「BattleSession → L0/service → BattleSession」，编译期报
 * {@code [Dagger/DependencyCycle]}。
 */
@Module
public final class BattleContextModule {
    /** 技能工厂依赖效果工厂与访问回退服务，同属 L0 叶子层。 */
    @Provides
    @BattleScope
    BattleSkillFactory provideSkillFactory(BattleEffectFactory effectFactory,
        BattleUnitAccessFallbackService accessFallback) {
        return new BattleSkillFactory(effectFactory, accessFallback);
    }

    /** 战斗内 ID 序列由图按本场入参提供，供单位注册表注入。 */
    @Provides
    @BattleScope
    LongSupplier provideBattleIdSupplier(BattleSeed seed) {
        return new BattleIdSupplier(seed);
    }

    /** 把只读单位查询窄接口绑定到 L0 权威实现，使窄接口成为编译期图里的真实节点。 */
    @Provides
    @BattleScope
    BattleUnitLookup provideUnitLookup(UnitRegistry unitRegistry) {
        return unitRegistry;
    }

    /** 把配置查询窄接口绑定到由图构造的 L0 承载者，SHALL NOT 在 provider 内 new 契约类。 */
    @Provides
    @BattleScope
    BattleConfigLookup provideConfigLookup(BattleConfigLookupImpl impl) {
        return impl;
    }

    /** 绑定本场具名配置源，由图按场构造同一实例供 L0 承载者委托。 */
    @Provides
    @BattleScope
    ProcessConfigSource provideConfigSource(ProcessSingletonSeed seed) {
        return new ProcessConfigSourceImpl(seed);
    }

    /** 把身份与 ID 窄接口绑定到由图构造的 L0 承载者。 */
    @Provides
    @BattleScope
    BattleIdentityAccess provideIdentityAccess(BattleIdentityAccessImpl impl) {
        return impl;
    }

    /** 把机器人技能态窄接口绑定到由图构造的 L0 承载者。 */
    @Provides
    @BattleScope
    BattleRobotSkillMemoryAccess provideRobotSkillMemoryAccess(BattleRobotSkillMemoryAccessImpl impl) {
        return impl;
    }

    /** 把只读玩家查询窄接口绑定到图内权威实现，保证与运行时同一实例。 */
    @Provides
    @BattleScope
    BattlePlayerLookup providePlayerLookup(PlayerRegistry registry) {
        return registry;
    }

    /** 绑定 AI 机器人玩家判定窄接口到图内权威实现，保证与运行时同一实例。 */
    @Provides
    @BattleScope
    PlayerAiRobotAccess providePlayerAiRobotAccess(PlayerRegistry registry) {
        return registry;
    }

    /** 把玩家绑定表具名读写窄接口绑定到本场 dao，供进程级薄转发层持有。 */
    @Provides
    @BattleScope
    PlayerBindingAccess providePlayerBindingAccess(PlayerBindingTable table) {
        return table;
    }

    /** 运行态共享容器由图提供，根对象与后续 L0 承载者 SHALL 持有同一实例。 */
    @Provides
    @BattleScope
    BattleRuntimeState provideRuntimeState() {
        return new BattleRuntimeState();
    }

}
