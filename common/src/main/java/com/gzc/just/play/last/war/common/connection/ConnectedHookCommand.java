package com.gzc.just.play.last.war.common.connection;

import io.netty.channel.Channel;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;
import com.gzc.just.play.last.war.common.distributed.ServiceInstance;

/** 连接建立命令：把 Netty 连接回调线程上的写收口到连接器状态 owner 线程。 */
public class ConnectedHookCommand implements ProcessGlobalCommand {

    private final NacosConnectorStateSink sink;

    private final String serviceName;

    private final ConnectionServerType serverType;

    private final ServiceInstance instance;

    private final Channel channel;

    /**
     * @param sink owner 线程内的状态窄接口
     * @param serviceName 服务名
     * @param serverType 服务类型
     * @param instance 目标实例
     * @param channel 已建立的连接
     */
    public ConnectedHookCommand(NacosConnectorStateSink sink, String serviceName,
        ConnectionServerType serverType, ServiceInstance instance, Channel channel) {
        this.sink = sink;
        this.serviceName = serviceName;
        this.serverType = serverType;
        this.instance = instance;
        this.channel = channel;
    }

    @Override
    public void execute() {
        sink.onConnectedInOwnerThread(serviceName, serverType, instance, channel);
    }
}
