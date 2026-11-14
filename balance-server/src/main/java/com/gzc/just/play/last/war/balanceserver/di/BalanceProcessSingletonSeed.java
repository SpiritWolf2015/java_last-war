package com.gzc.just.play.last.war.balanceserver.di;

import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;

/**
 * 平衡服进程级单例的显式集合：由启动壳在构造期一次性打包，经 {@code @BindsInstance} 进入编译期 DI 图。
 *
 * <p>8.2d-1 起 {@code ServerManager} 改由图直接构造，seed 只保留启动壳持有的外部客户端对象；
 * SHALL NOT 提供按类型查询的全局入口，SHALL NOT 在装配期回填字段。
 */
public final class BalanceProcessSingletonSeed {

    private final ServiceDiscovery serviceDiscovery;

    /**
     * 构造进程级单例显式集合。
     *
     * @param serviceDiscovery Nacos 服务发现客户端（启动壳持有的外部客户端对象）
     */
    public BalanceProcessSingletonSeed(ServiceDiscovery serviceDiscovery) {
        this.serviceDiscovery = serviceDiscovery;
    }

    /**
     * 获取 Nacos 服务发现客户端。
     *
     * @return Nacos 服务发现客户端
     */
    public ServiceDiscovery getServiceDiscovery() {
        return serviceDiscovery;
    }
}
