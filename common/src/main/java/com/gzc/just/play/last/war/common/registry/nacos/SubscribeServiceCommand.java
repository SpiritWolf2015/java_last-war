package com.gzc.just.play.last.war.common.registry.nacos;

import java.util.List;
import java.util.function.Consumer;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;
import com.gzc.just.play.last.war.common.distributed.ServiceInstance;

/** 服务订阅命令：把启动线程 / 连接线程上的订阅写收口到发现状态 owner 线程。 */
public class SubscribeServiceCommand implements ProcessGlobalCommand {

    private final NacosDiscoveryStateSink sink;

    private final String serviceName;

    private final Consumer<List<ServiceInstance>> listener;

    /**
     * @param sink owner 线程内的状态窄接口
     * @param serviceName 服务名
     * @param listener 业务订阅者
     */
    public SubscribeServiceCommand(NacosDiscoveryStateSink sink, String serviceName,
        Consumer<List<ServiceInstance>> listener) {
        this.sink = sink;
        this.serviceName = serviceName;
        this.listener = listener;
    }

    @Override
    public void execute() throws Exception {
        sink.subscribeInOwnerThread(serviceName, listener);
    }
}
