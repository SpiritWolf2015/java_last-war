package com.gzc.just.play.last.war.sceneserver.gs;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/**
 * Gate 连接巡检命令：把 30s 巡检投递到进程全局 actor 线程执行。
 */
public class CheckGateConnectionsCommand implements ProcessGlobalCommand {

    /** 承载巡检逻辑的窄接口。 */
    private final GateRegistryOwnerSink sink;

    public CheckGateConnectionsCommand(GateRegistryOwnerSink sink) {
        this.sink = sink;
    }

    @Override
    public void execute() {
        sink.checkConnectionsInOwnerThread();
    }
}
