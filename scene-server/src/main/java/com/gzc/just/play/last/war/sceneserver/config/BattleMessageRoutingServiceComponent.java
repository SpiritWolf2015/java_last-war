package com.gzc.just.play.last.war.sceneserver.config;

import javax.inject.Singleton;

import dagger.BindsInstance;
import dagger.Component;

import com.gzc.just.play.last.war.sceneserver.service.BattleMessageRoutingService;
import com.gzc.just.play.last.war.sceneserver.service.BattleMessageService;
import com.gzc.just.play.last.war.sceneserver.util.BattleMessageParser;

/**
 * 战斗消息路由服务的编译期子图：解析器与消息服务经 {@code @BindsInstance} 提供，
 * 显式工厂只做 provision 转发，SHALL NOT 手写 {@code new} 构造第二套实例。
 */
@Singleton
@Component
public interface BattleMessageRoutingServiceComponent {

    /** 获取由图构造的战斗消息路由服务。 */
    BattleMessageRoutingService battleMessageRoutingService();

    /** 构建器：解析器与消息服务由显式工厂提供。 */
    @Component.Builder
    interface Builder {
        /** 绑定战斗消息解析器。 */
        @BindsInstance
        Builder battleMessageParser(BattleMessageParser parser);

        /** 绑定同一次装配构造的战斗消息服务。 */
        @BindsInstance
        Builder battleMessageService(BattleMessageService service);

        /** 构建编译期子图。 */
        BattleMessageRoutingServiceComponent build();
    }

    /** 按装配期依赖创建子图，供显式工厂转发。 */
    static BattleMessageRoutingServiceComponent create(BattleMessageParser battleMessageParser,
        BattleMessageService battleMessageService) {
        return DaggerBattleMessageRoutingServiceComponent.builder()
            .battleMessageParser(battleMessageParser)
            .battleMessageService(battleMessageService)
            .build();
    }
}
