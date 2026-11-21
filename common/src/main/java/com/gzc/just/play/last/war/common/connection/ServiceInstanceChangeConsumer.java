package com.gzc.just.play.last.war.common.connection;

import java.util.List;
import java.util.function.Consumer;

import com.gzc.just.play.last.war.common.distributed.ServiceInstance;

/** 服务实例变更回调：把 Nacos 订阅回调转发给 NacosAwareConnector 处理。 */
public class ServiceInstanceChangeConsumer implements Consumer<List<ServiceInstance>> {

    private final NacosAwareConnector host;
    private final String serviceName;
    private final ServerConnectionManager.ServerType serverType;

    /**
     * 构造回调。
     *
     * @param host 连接器宿主
     * @param serviceName 服务名
     * @param serverType 服务类型
     */
    public ServiceInstanceChangeConsumer(NacosAwareConnector host, String serviceName,
        ServerConnectionManager.ServerType serverType) {
        this.host = host;
        this.serviceName = serviceName;
        this.serverType = serverType;
    }

    @Override
    public void accept(List<ServiceInstance> instances) {
        host.handleServiceInstancesChange(serviceName, serverType, instances);
    }
}
