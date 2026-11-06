package com.gzc.just.play.last.war.sceneserver.battle.di;

import dagger.BindsInstance;
import dagger.Subcomponent;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageRouter;
import com.gzc.just.play.last.war.sceneserver.battle.processor.VirtualThreadBattleMessageProcessor;

/**
 * 每场战斗的业务对象图。
 *
 * <p>战斗根对象是本组件的唯一出口：战斗级 service 与进程级配置由 BattleSessionModule 集中装配，
 * 由编译期校验注入参数；跨战斗 SHALL NOT 共享本组件实例。
 */
@BattleScope
@Subcomponent(modules = {BattleSessionModule.class, BattleMessageRoutingModule.class,
    GuideBattleMessageRoutingModule.class})
public interface BattleComponent {

    /**
     * 战斗根对象：本场战斗对象图的唯一出口。
     *
     * @return 本场战斗的战斗根对象
     */
    BattleSession battleSession();

    /** 本场战斗的消息路由器（@BattleScope，跨战斗不共享）。 */
    BattleMessageRouter battleMessageRouter();

    /** 本场战斗的消息处理器（@BattleScope，持有本场 service 编排）。 */
    VirtualThreadBattleMessageProcessor battleMessageProcessor();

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
