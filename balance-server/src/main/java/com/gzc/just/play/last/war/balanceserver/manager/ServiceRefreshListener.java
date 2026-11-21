package com.gzc.just.play.last.war.balanceserver.manager;

import java.util.List;
import java.util.function.Consumer;

import com.gzc.just.play.last.war.common.distributed.ServiceInstance;

/** Nacos 服务变更监听器：把原本的 lambda 改写为具名顶层类，满足 JVM 热更友好规范 H2。 */
public class ServiceRefreshListener implements Consumer<List<ServiceInstance>> {

    private final ServerManager serverManager;

    private final String serviceName;

    /**
     * 构造监听器。
     *
     * @param serverManager 服务器视图管理器
     * @param serviceName 订阅的服务名
     */
    public ServiceRefreshListener(ServerManager serverManager, String serviceName) {
        this.serverManager = serverManager;
        this.serviceName = serviceName;
    }

    @Override
    public void accept(List<ServiceInstance> instances) {
        serverManager.refreshService(serviceName, instances);
    }
}
