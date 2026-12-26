package com.gzc.just.play.last.war.common.connection;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 连接器关闭命令：由装配入口关闭时投递，在 owner 线程内释放订阅与连接状态。 */
public class ShutdownConnectorCommand implements ProcessGlobalCommand {

    private final NacosConnectorStateSink sink;

    /**
     * @param sink owner 线程内的状态窄接口
     */
    public ShutdownConnectorCommand(NacosConnectorStateSink sink) {
        this.sink = sink;
    }

    @Override
    public void execute() {
        sink.shutdownInOwnerThread();
    }
}
