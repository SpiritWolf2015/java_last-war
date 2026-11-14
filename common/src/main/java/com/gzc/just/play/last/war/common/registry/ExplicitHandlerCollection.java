package com.gzc.just.play.last.war.common.registry;

import java.util.Collection;
import java.util.Objects;
import java.util.Set;

import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.layer.process.ProcessPojo;

/**
 * 构造期显式处理器集合：把原先按类型收集的业务 bean 收敛为唯一不可变集合值对象。
 *
 * <p>8.2b-2a 起由 {@code ExplicitCollectionConfig} 单点构造；后续子批只需替换该装配点的
 * 元素来源为各模块 {@code RootComponent.handlers()}，SHALL NOT 再改动 registry / scanner。
 */
public final class ExplicitHandlerCollection implements ProcessPojo {

    private final Set<SimpleMessageHandler> handlers;

    /**
     * 构造显式集合。
     *
     * @param handlers 处理器集合，SHALL NOT 为 null
     */
    public ExplicitHandlerCollection(Collection<SimpleMessageHandler> handlers) {
        Objects.requireNonNull(handlers, "handlers");
        this.handlers = Set.copyOf(handlers);
    }

    /**
     * 获取不可变处理器集合。
     *
     * @return 处理器集合
     */
    public Set<SimpleMessageHandler> handlers() {
        return handlers;
    }
}
