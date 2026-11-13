package com.gzc.just.play.last.war.balanceserver.di;

import com.gzc.just.play.last.war.balanceserver.manager.ServerManager;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;

/**
 * 平衡服进程级单例的显式集合：由启动壳在构造期一次性打包，经 {@code @BindsInstance} 进入编译期 DI 图。
 *
 * <p>沿用批次 7 的 seed 过渡态：业务类注解清除留 8.2d，本轮先把现有进程级对象与
 * 外部客户端对象显式列出。balance pom 未声明 lombok，故用显式构造器与 getter 代替模板的
 * {@code @Getter @RequiredArgsConstructor}；语义与 scene 模板一致。
 * SHALL NOT 提供按类型查询的全局入口，SHALL NOT 在装配期回填字段。
 */
public final class BalanceProcessSingletonSeed {

    private final ServerManager serverManager;

    private final ServiceDiscovery serviceDiscovery;

    /**
     * 构造进程级单例显式集合。
     *
     * @param serverManager 平衡服服务器视图管理器
     * @param serviceDiscovery Nacos 服务发现客户端（启动壳持有的外部客户端对象）
     */
    public BalanceProcessSingletonSeed(ServerManager serverManager, ServiceDiscovery serviceDiscovery) {
        this.serverManager = serverManager;
        this.serviceDiscovery = serviceDiscovery;
    }

    /**
     * 获取平衡服服务器视图管理器。
     *
     * @return 平衡服服务器视图管理器
     */
    public ServerManager getServerManager() {
        return serverManager;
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
