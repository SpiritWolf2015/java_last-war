package com.gzc.just.play.last.war.common.di;

import java.util.Set;

import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;

/**
 * 由图提供的处理器集合贡献点：各模块图入口实现，由 {@link ExplicitCollectionConfig} 聚合。
 *
 * <p>all-in-one 会收集所有模块图入口的 contribution 聚成全集；尚未接入的模块由装配点回退到
 * 容器声明式收集，因此渐进接入 SHALL NOT 造成第二装配点或 bean 定义冲突。
 */
@FunctionalInterface
public interface HandlerCollectionContribution {

    /**
     * 获取由图提供的处理器集合。
     *
     * @return 处理器集合，SHALL NOT 为 null
     */
    Set<SimpleMessageHandler> handlers();
}
