package com.gzc.just.play.last.war.common.di;

import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.common.serializer.DeserializerConfigSource;

/**
 * 默认反序列化配置贡献点（8.2d-2-4 过渡态）：注入容器内所有
 * {@link DeserializerConfigSource} bean，交给唯一装配点聚合。
 *
 * <p>与 8.2b-2b-1 的 handler 收敛同构：装配点 SHALL 只按
 * {@code DeserializerConfigContribution} 聚合，不再直接按类型收集。
 * 后续 8.2d-2 清 7 个 {@code *DeserializerConfig} 的 {@code @Component} 时 SHALL
 * 由各模块显式清单 / 图集合提供 contribution，SHALL NOT 继续依赖容器扫描。
 */
@Component
public class SpringDeserializerConfigContribution implements DeserializerConfigContribution {

    private final Set<DeserializerConfigSource> configs;

    /**
     * 构造默认贡献点。
     *
     * @param configs 容器内的反序列化配置 bean 列表
     */
    public SpringDeserializerConfigContribution(List<DeserializerConfigSource> configs) {
        this.configs = Set.copyOf(configs);
    }

    @Override
    public Set<DeserializerConfigSource> configs() {
        return configs;
    }
}
