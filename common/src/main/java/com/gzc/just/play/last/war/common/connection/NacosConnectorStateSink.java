package com.gzc.just.play.last.war.common.connection;

import java.util.List;

import io.netty.channel.Channel;

import com.gzc.just.play.last.war.common.distributed.ServiceInstance;

/** Nacos 连接器状态在单 owner 线程内的窄接口：命令只依赖本接口，SHALL NOT 持有进程级状态对象。 */
public interface NacosConnectorStateSink {

    /** 在 owner 线程内处理服务实例变更。 */
    void onServiceInstancesChangeInOwnerThread(String serviceName, ConnectionServerType serverType,
        List<ServiceInstance> instances);

    /** 在 owner 线程内承接连接建立回调。 */
    void onConnectedInOwnerThread(String serviceName, ConnectionServerType serverType,
        ServiceInstance instance, Channel channel);

    /** 在 owner 线程内取消订阅、停止心跳并清空状态。 */
    void shutdownInOwnerThread();
}
