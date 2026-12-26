package com.gzc.just.play.last.war.common.connection;

import java.util.List;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;
import com.gzc.just.play.last.war.common.distributed.ServiceInstance;

/** 服务实例变更命令：把 Nacos 订阅回调线程上的写收口到连接器状态 owner 线程。 */
public class ServiceInstancesChangeCommand implements ProcessGlobalCommand {

    private final NacosConnectorStateSink sink;

    private final String serviceName;

    private final ConnectionServerType serverType;

    private final List<ServiceInstance> instances;

    /**
     * @param sink owner 线程内的状态窄接口
     * @param serviceName 服务名
     * @param serverType 服务类型
     * @param instances 不可变实例列表快照
     */
    public ServiceInstancesChangeCommand(NacosConnectorStateSink sink, String serviceName,
        ConnectionServerType serverType, List<ServiceInstance> instances) {
        this.sink = sink;
        this.serviceName = serviceName;
        this.serverType = serverType;
        this.instances = instances;
    }

    @Override
    public void execute() {
        sink.onServiceInstancesChangeInOwnerThread(serviceName, serverType, instances);
    }
}
