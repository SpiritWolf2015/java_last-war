package com.gzc.just.play.last.war.common.connection;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 心跳启动命令：由装配入口投递。 */
public class StartHeartbeatCommand implements ProcessGlobalCommand {

    private final ServerConnectionStateSink sink;

    /** 构造命令。 */
    public StartHeartbeatCommand(ServerConnectionStateSink sink) {
        this.sink = sink;
    }

    @Override
    public void execute() {
        sink.startHeartbeatInOwnerThread();
    }
}
