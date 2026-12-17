package com.gzc.just.play.last.war.sceneserver.battle.di;

import dagger.BindsInstance;
import dagger.Subcomponent;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleRuntimeContext;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSpecializedLifecycle;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleRuntimeState;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageRouter;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleHurtRuleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookupImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleRobotSkillMemoryAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;

/**
 * 每场战斗的业务对象图。
 *
 * <p>战斗根对象是本组件的唯一出口：战斗级 service 与进程级配置由 BattleSessionModule 集中装配，
 * 由编译期校验注入参数；跨战斗 SHALL NOT 共享本组件实例。
 *
 * <p>阶段 A：{@link BattleContextModule} 把 L0 能力底座与只读窄接口纳入编译期图，
 * 使「实现者 ↔ 根对象」的依赖边可被 Dagger 检出环。
 */
@BattleScope
@Subcomponent(modules = {BattleSessionModule.class, BattleMessageRoutingModule.class,
    GuideBattleMessageRoutingModule.class, BattleContextModule.class, BattleCapabilityModule.class})
public interface BattleComponent {

    /**
     * 战斗根对象：本场战斗对象图的唯一出口。
     *
     * @return 本场战斗的战斗根对象
     */
    BattleSession battleSession();

    /** 本场战斗的消息路由器（@BattleScope，跨战斗不共享）。 */
    BattleMessageRouter battleMessageRouter();

    /** 本场受击规则服务（@BattleScope），供根对象外的调用方注入。 */
    BattleHurtRuleService hurtRuleService();

    /** 本场生命周期特化钩子（@BattleScope），按战斗类型选择具名实现。 */
    BattleSpecializedLifecycle specializedLifecycle();

    /** 本场配置承载者（@BattleScope），供测试装配后注入配置。 */
    BattleConfigLookupImpl configLookupImpl();

    /** L0 只读单位查询能力：与 battleSession 共享同一 UnitRegistry。 */
    BattleUnitLookup unitLookup();

    /** L0 只读玩家查询能力：与 battleSession 共享同一 PlayerRegistry。 */
    BattlePlayerLookup playerLookup();

    /** L0 只读配置查询能力：只依赖进程级配置，不与战斗根对象形成环。 */
    BattleConfigLookup configLookup();

    /** 运行态共享容器：根对象与后续 L0 承载者持有同一实例，跨战斗隔离。 */
    BattleRuntimeState runtimeState();

    /** 随机源与战斗内 ID 序列：根对象与 L0 承载者持有同一实例，跨战斗隔离。 */
    BattleRuntimeContext runtimeContext();

    /** 身份与 ID 窄接口：与 battleSession 共享同一份运行态与 ID 序列。 */
    BattleIdentityAccess identityAccess();

    /** 机器人技能态窄接口：与 battleSession 共享同一状态容器。 */
    BattleRobotSkillMemoryAccess robotSkillMemoryAccess();

    /** 每场战斗的组件工厂，由进程级根组件提供。 */
    @Subcomponent.Factory
    interface Factory {

        /**
         * 用本场入参创建独立的战斗组件。
         *
         * @param seed 本场战斗的创建入参
         * @return 独立的战斗组件
         */
        BattleComponent create(@BindsInstance BattleSeed seed);
    }
}
