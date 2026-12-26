package com.gzc.just.play.last.war.common.connection;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 心跳巡检命令：把调度线程上的读写收口到连接状态 owner 线程。 */
public class HeartbeatTickCommand implements ProcessGlobalCommand {

    private final ServerConnectionStateSink sink;

    /** 构造命令。 */
    public HeartbeatTickCommand(ServerConnectionStateSink sink) {
        this.sink = sink;
    }

    @Override
    public void execute() {
        sink.heartbeatTickInOwnerThread();
    }
}
