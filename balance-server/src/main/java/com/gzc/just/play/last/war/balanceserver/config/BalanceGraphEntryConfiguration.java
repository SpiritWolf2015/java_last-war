package com.gzc.just.play.last.war.balanceserver.config;

import java.util.List;

import com.gzc.just.play.last.war.balanceserver.bootstrap.BalanceProcessGraphEntry;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;

/**
 * 平衡服图入口的显式工厂（8.2c-8b-1a）。
 *
 * <p>原 {@code @Component} 由本类的显式工厂方法替代，SHALL NOT 再依赖组件扫描注册图入口；
 * 构造参数由 {@code BalanceRuntimeBootstrap} 显式传入（handler 集合先传空，图初始化后
 * 再由装配器显式构造处理器集合），图入口的初始化与关闭由启动壳显式调用，
 * SHALL NOT 引入第二装配入口。
 */
public class BalanceGraphEntryConfiguration {

    /** 构造本服图入口。 */
    public BalanceProcessGraphEntry balanceProcessGraphEntry(
            ServiceDiscovery serviceDiscovery, List<SimpleMessageHandler> springHandlers) {
        return new BalanceProcessGraphEntry(serviceDiscovery, springHandlers);
    }
}
