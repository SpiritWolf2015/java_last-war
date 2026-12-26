package com.gzc.just.play.last.war.robotclient;

import java.util.List;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;
import com.gzc.just.play.last.war.common.distributed.ServiceInstance;

/** 实例变更命令：把订阅回调线程上的写收口到 robot 全局 actor。 */
public class InstancesUpdateCommand implements ProcessGlobalCommand {

    private final NacosWatcherStateSink sink;

    private final String serviceName;

    private final List<ServiceInstance> instances;

    /**
     * @param sink owner 线程内的状态窄接口
     * @param serviceName 服务名
     * @param instances 不可变实例列表快照
     */
    public InstancesUpdateCommand(NacosWatcherStateSink sink, String serviceName,
        List<ServiceInstance> instances) {
        this.sink = sink;
        this.serviceName = serviceName;
        this.instances = instances;
    }

    @Override
    public void execute() {
        sink.onInstancesUpdateInOwnerThread(serviceName, instances);
    }
}
