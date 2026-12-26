package com.gzc.just.play.last.war.common.registry.nacos;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 发现客户端关闭命令：由装配入口关闭时投递，在 owner 线程内释放 Nacos 资源。 */
public class CloseDiscoveryCommand implements ProcessGlobalCommand {

    private final NacosDiscoveryStateSink sink;

    /**
     * @param sink owner 线程内的状态窄接口
     */
    public CloseDiscoveryCommand(NacosDiscoveryStateSink sink) {
        this.sink = sink;
    }

    @Override
    public void execute() {
        sink.closeInOwnerThread();
    }
}
