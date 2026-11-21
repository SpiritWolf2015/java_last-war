package com.gzc.just.play.last.war.common.connection;

import java.util.function.Consumer;

import io.netty.channel.Channel;

import com.gzc.just.play.last.war.common.distributed.ServiceInstance;

/** 连接建立成功回调：转发到 NacosAwareConnector 的 onConnected 钩子。 */
public class OnConnectedHook implements Consumer<Channel> {

    private final NacosAwareConnector host;
    private final String serviceName;
    private final ServerConnectionManager.ServerType serverType;
    private final ServiceInstance instance;

    /**
     * 构造回调。
     *
     * @param host 连接器宿主
     * @param serviceName 服务名
     * @param serverType 服务类型
     * @param instance 目标实例
     */
    public OnConnectedHook(NacosAwareConnector host, String serviceName,
        ServerConnectionManager.ServerType serverType, ServiceInstance instance) {
        this.host = host;
        this.serviceName = serviceName;
        this.serverType = serverType;
        this.instance = instance;
    }

    @Override
    public void accept(Channel channel) {
        host.handleConnected(serviceName, serverType, instance, channel);
    }
}
