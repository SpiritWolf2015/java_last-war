package com.gzc.just.play.last.war.common.di;

import javax.inject.Singleton;

import dagger.BindsInstance;
import dagger.Component;

import com.gzc.just.play.last.war.common.registry.ExplicitHandlerCollection;
import com.gzc.just.play.last.war.common.registry.MessageHandlerRegistry;

/**
 * 显式处理器注册表的编译期子图：构造期集合经 {@code @BindsInstance} 提供，
 * 每次 provision 由图构造独立的只读注册表，SHALL NOT 手写 {@code new} 构造第二套实例。
 */
@Singleton
@Component
public interface HandlerRegistryComponent {

    /** 获取由图构造的消息处理器注册表。 */
    MessageHandlerRegistry messageHandlerRegistry();

    /** 构建器：构造期显式集合由唯一装配点提供。 */
    @Component.Builder
    interface Builder {

        /** 绑定构造期显式处理器集合。 */
        @BindsInstance
        Builder explicitHandlers(ExplicitHandlerCollection handlers);

        /** 构建编译期子图。 */
        HandlerRegistryComponent build();
    }

    /** 按构造期集合创建子图，供唯一显式装配点转发。 */
    static HandlerRegistryComponent create(ExplicitHandlerCollection handlers) {
        return DaggerHandlerRegistryComponent.builder().explicitHandlers(handlers).build();
    }
}
