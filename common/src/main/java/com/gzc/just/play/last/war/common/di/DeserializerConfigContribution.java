package com.gzc.just.play.last.war.common.di;

import java.util.Set;

import com.gzc.just.play.last.war.common.serializer.DeserializerConfigSource;

/**
 * 反序列化配置集合的贡献点：由启动壳 / 图入口实现，由 {@link ExplicitCollectionConfig} 聚合。
 *
 * <p>与 {@link HandlerCollectionContribution} 对称：all-in-one 与各模块启动壳共用
 * common 装配点，SHALL NOT 出现第二装配点；后续子批 SHALL 把元素来源从容器扫描
 * 换成各模块的显式清单 / 图集合。
 */
@FunctionalInterface
public interface DeserializerConfigContribution {

    /**
     * 获取由图 / 启动壳提供的反序列化配置集合。
     *
     * @return 配置集合，SHALL NOT 为 null
     */
    Set<DeserializerConfigSource> configs();
}
