package com.gzc.just.play.last.war.common.registry.nacos;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 服务取消订阅命令：把关闭线程上的注销写收口到发现状态 owner 线程。 */
public class UnsubscribeServiceCommand implements ProcessGlobalCommand {

    private final NacosDiscoveryStateSink sink;

    private final String serviceName;

    /**
     * @param sink owner 线程内的状态窄接口
     * @param serviceName 服务名
     */
    public UnsubscribeServiceCommand(NacosDiscoveryStateSink sink, String serviceName) {
        this.sink = sink;
        this.serviceName = serviceName;
    }

    @Override
    public void execute() throws Exception {
        sink.unsubscribeInOwnerThread(serviceName);
    }
}
