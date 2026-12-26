package com.gzc.just.play.last.war.common.connection;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 状态机驱动命令：把调度线程上的写收口到连接状态 owner 线程。 */
public class DriveStateCommand implements ProcessGlobalCommand {

    private final ServerConnectionStateSink sink;

    private final ConnectionServerType serverType;

    private final ConnectionFsm fsm;

    /** 构造命令。 */
    public DriveStateCommand(ServerConnectionStateSink sink, ConnectionServerType serverType, ConnectionFsm fsm) {
        this.sink = sink;
        this.serverType = serverType;
        this.fsm = fsm;
    }

    @Override
    public void execute() {
        sink.driveStateInOwnerThread(serverType, fsm);
    }
}
