package com.gzc.just.play.last.war.common.di;

import java.util.Set;

import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.common.heartbeat.ServerHeartbeatDeserializerConfig;
import com.gzc.just.play.last.war.common.serializer.DeserializerConfigSource;

/**
 * common 自身反序列化配置的贡献点（8.2d-2-4c 起收窄）。
 *
 * <p>8.2d-2-4a 的过渡态按类型注入容器内所有 {@link DeserializerConfigSource} bean；
 * 8.2d-2-4c 清掉 7 个 {@code *DeserializerConfig} 的 {@code @Component} 后，本类 SHALL NOT
 * 再依赖容器扫描，只显式贡献 common 自身的心跳反序列化配置。其余 6 个模块由各自
 * {@code *ProcessGraphEntry} 实现 {@link DeserializerConfigContribution} 贡献本服配置；
 * 唯一装配点 {@link ExplicitCollectionConfig} 按 contribution 聚合，接口不变。
 */
@Component
public class CommonDeserializerConfigContribution implements DeserializerConfigContribution {

    private final Set<DeserializerConfigSource> configs = Set.of(new ServerHeartbeatDeserializerConfig());

    @Override
    public Set<DeserializerConfigSource> configs() {
        return configs;
    }
}
