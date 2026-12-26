package com.gzc.just.play.last.war.common.connection;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 连接管理器关闭命令：在 owner 线程内释放调度器与连接。 */
public class ShutdownConnectionCommand implements ProcessGlobalCommand {

    private final ServerConnectionStateSink sink;

    /** 构造命令。 */
    public ShutdownConnectionCommand(ServerConnectionStateSink sink) {
        this.sink = sink;
    }

    @Override
    public void execute() {
        sink.shutdownInOwnerThread();
    }
}
