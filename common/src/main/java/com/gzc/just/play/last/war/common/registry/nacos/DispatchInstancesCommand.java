package com.gzc.just.play.last.war.common.registry.nacos;

import java.util.List;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;
import com.gzc.just.play.last.war.common.distributed.ServiceInstance;

/** 实例变更扇出命令：把 Nacos 订阅回调线程上的读与回调发布收口到发现状态 owner 线程。 */
public class DispatchInstancesCommand implements ProcessGlobalCommand {

    private final NacosDiscoveryStateSink sink;

    private final String serviceName;

    private final List<ServiceInstance> instances;

    /**
     * @param sink owner 线程内的状态窄接口
     * @param serviceName 服务名
     * @param instances 不可变实例列表快照
     */
    public DispatchInstancesCommand(NacosDiscoveryStateSink sink, String serviceName,
        List<ServiceInstance> instances) {
        this.sink = sink;
        this.serviceName = serviceName;
        this.instances = instances;
    }

    @Override
    public void execute() {
        sink.dispatchInstancesInOwnerThread(serviceName, instances);
    }
}
