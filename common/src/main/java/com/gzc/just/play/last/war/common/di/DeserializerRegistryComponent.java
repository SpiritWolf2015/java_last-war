package com.gzc.just.play.last.war.common.di;

import javax.inject.Singleton;

import dagger.BindsInstance;
import dagger.Component;

import com.gzc.just.play.last.war.common.scanner.MessageDeserializerScanner;
import com.gzc.just.play.last.war.common.serializer.ExplicitDeserializerConfigCollection;

/**
 * 显式反序列化注册表的编译期子图：构造期集合经 {@code @BindsInstance} 提供，
 * 每次 provision 由图构造独立的只读注册表，SHALL NOT 手写 {@code new} 构造第二套实例。
 */
@Singleton
@Component
public interface DeserializerRegistryComponent {

    /** 获取由图构造的消息反序列化注册表。 */
    MessageDeserializerScanner messageDeserializerScanner();

    /** 构建器：构造期显式集合由唯一装配点提供。 */
    @Component.Builder
    interface Builder {

        /** 绑定构造期显式配置集合。 */
        @BindsInstance
        Builder explicitConfigs(ExplicitDeserializerConfigCollection configs);

        /** 构建编译期子图。 */
        DeserializerRegistryComponent build();
    }

    /** 按构造期集合创建子图，供唯一显式装配点转发。 */
    static DeserializerRegistryComponent create(ExplicitDeserializerConfigCollection configs) {
        return DaggerDeserializerRegistryComponent.builder().explicitConfigs(configs).build();
    }
}
