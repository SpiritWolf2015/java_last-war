package com.gzc.just.play.last.war.common.serializer;

import java.util.Collection;
import java.util.Objects;
import java.util.Set;

import com.gzc.just.play.last.war.common.layer.process.ProcessPojo;

/**
 * 构造期显式反序列化配置集合：与处理器集合对称，收敛为唯一不可变集合值对象。
 *
 * <p>8.2b-2a 起由 {@code ExplicitCollectionConfig} 单点构造，后续子批只替换该装配点的元素来源。
 */
public final class ExplicitDeserializerConfigCollection implements ProcessPojo {

    private final Set<DeserializerConfigSource> configs;

    /**
     * 构造显式集合。
     *
     * @param configs 反序列化配置集合，SHALL NOT 为 null
     */
    public ExplicitDeserializerConfigCollection(Collection<DeserializerConfigSource> configs) {
        Objects.requireNonNull(configs, "configs");
        this.configs = Set.copyOf(configs);
    }

    /**
     * 获取不可变配置集合。
     *
     * @return 配置集合
     */
    public Set<DeserializerConfigSource> configs() {
        return configs;
    }
}
