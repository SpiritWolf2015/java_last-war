package com.gzc.just.play.last.war.balanceserver.manager;

import java.util.List;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;
import com.gzc.just.play.last.war.common.distributed.ServiceInstance;

/**
 * 服务视图刷新命令：把 Nacos 订阅回调的刷新动作投递到进程全局 actor 线程执行。
 */
public class RefreshServersCommand implements ProcessGlobalCommand {

    private final ServerViewRefreshSink sink;

    private final String serviceName;

    private final List<ServiceInstance> instances;

    public RefreshServersCommand(ServerViewRefreshSink sink, String serviceName,
        List<ServiceInstance> instances) {
        this.sink = sink;
        this.serviceName = serviceName;
        this.instances = instances;
    }

    @Override
    public void execute() {
        sink.refreshServers(serviceName, instances);
    }
}
