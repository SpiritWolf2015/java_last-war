package com.gzc.just.play.last.war.sceneserver.battle.di;

import dagger.Module;
import dagger.Provides;

import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSkillMemory;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleRuntimeContext;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleRuntimeState;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookupImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleDataSource;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccessImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerRuntimeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleRobotSkillMemoryAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleRobotSkillMemoryAccessImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.PlayerBindingTable;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitTable;
import com.gzc.just.play.last.war.sceneserver.config.AltarBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.CommonWildMonsterConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideHurtBuildConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapBaseConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapObjConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.effect.factory.BattleEffectFactory;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfigManager;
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
        BattleSkillFactory skillFactory, UnitTable unitTable) {
        return new UnitRegistry(skillConfig, new BattleIdSupplier(seed), skillFactory, unitTable);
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
    BattlePlayerRuntimeService providePlayerRuntimeService(PlayerBindingTable playerBindingTable) {
        return new BattlePlayerRuntimeService(playerBindingTable);
    }

    /** 把只读玩家查询窄接口绑定到 service 持有的权威实现，保证与运行时同一实例。 */
    @Provides
    @BattleScope
    BattlePlayerLookup providePlayerLookup(BattlePlayerRuntimeService playerRuntimeService) {
        return playerRuntimeService.getPlayerRegistry();
    }

    /** 配置查询窄接口绑定到只依赖进程级配置的 L0 承载者，10 个配置管理器已在根组件图里。 */
    @Provides
    @BattleScope
    BattleConfigLookup provideConfigLookup(UnitConfigManager unitConfig, SkillConfigManager skillConfig,
        RobotAiConfigManager robotAiConfig, PassiveSkillConfigManager passiveSkillConfig,
        MapObjConfigManager mapObjConfig, AltarBornNpcConfigManager altarBornNpcConfig,
        CommonWildMonsterConfigManager commonWildMonsterConfig,
        GuideHurtBuildConfigManager guideHurtBuildConfig, GuideBornNpcConfigManager guideBornNpcConfig,
        MapBaseConfigManager mapBaseConfig) {
        return new BattleConfigLookupImpl(unitConfig, skillConfig, robotAiConfig, passiveSkillConfig,
            mapObjConfig, altarBornNpcConfig, commonWildMonsterConfig, guideHurtBuildConfig,
            guideBornNpcConfig, mapBaseConfig);
    }

    /** 运行态共享容器由图提供，根对象与后续 L0 承载者 SHALL 持有同一实例。 */
    @Provides
    @BattleScope
    BattleRuntimeState provideRuntimeState() {
        return new BattleRuntimeState();
    }

    /** 随机源与战斗内 ID 序列由图提供，根对象与 L0 承载者 SHALL 持有同一实例。 */
    @Provides
    @BattleScope
    BattleRuntimeContext provideRuntimeContext(BattleSeed seed) {
        return new BattleRuntimeContext(seed.getBattleId(), seed.getMiniBattleObjNum());
    }

    /** 身份与 ID 窄接口绑定到只依赖两份 L0 叶子对象的承载者。 */
    @Provides
    @BattleScope
    BattleIdentityAccess provideIdentityAccess(BattleRuntimeContext runtimeContext,
        BattleRuntimeState runtimeState) {
        return new BattleIdentityAccessImpl(runtimeContext, runtimeState);
    }

    /** 机器人行为树状态容器由图提供，根对象与 L0 承载者 SHALL 持有同一实例。 */
    @Provides
    @BattleScope
    RobotSkillMemory provideRobotSkillMemory() {
        return new RobotSkillMemory();
    }

    /** 机器人技能态窄接口绑定到只依赖 L0 状态容器的承载者。 */
    @Provides
    @BattleScope
    BattleRobotSkillMemoryAccess provideRobotSkillMemoryAccess(RobotSkillMemory robotSkillMemory) {
        return new BattleRobotSkillMemoryAccessImpl(robotSkillMemory);
    }

    /** 单位表由图提供，是本场战斗唯一持有单位实体引用的 dao 层内存表。 */
    @Provides
    @BattleScope
    UnitTable provideUnitTable() {
        return new UnitTable();
    }

    /** 统一数据源门面由图提供，只做路由与单行委托，跨战斗不共享。 */
    @Provides
    @BattleScope
    BattleDataSource provideBattleDataSource(UnitTable unitTable,
        PlayerBindingTable playerBindingTable) {
        return new BattleDataSource(unitTable, playerBindingTable);
    }

    /** 玩家绑定表由图提供，per-battle 作用域内复用，跨场隔离。 */
    @Provides
    @BattleScope
    PlayerBindingTable providePlayerBindingTable() {
        return new PlayerBindingTable();
    }
}
