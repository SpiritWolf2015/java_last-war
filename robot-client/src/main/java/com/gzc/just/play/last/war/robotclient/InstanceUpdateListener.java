package com.gzc.just.play.last.war.robotclient;

import java.util.List;
import java.util.function.Consumer;

import com.gzc.just.play.last.war.common.distributed.ServiceInstance;

/** Nacos 实例变更监听器：把 subscribe 的 lambda 改写为具名 Consumer。 */
public class InstanceUpdateListener implements Consumer<List<ServiceInstance>> {

    private final NacosServiceWatcher watcher;

    private final String serviceName;

    /**
     * 构造监听器。
     *
     * @param watcher 服务发现监听器
     * @param serviceName 服务名
     */
    public InstanceUpdateListener(NacosServiceWatcher watcher, String serviceName) {
        this.watcher = watcher;
        this.serviceName = serviceName;
    }

    @Override
    public void accept(List<ServiceInstance> instances) {
        watcher.onInstancesUpdate(serviceName, instances);
    }
}
