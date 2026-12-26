package com.gzc.just.play.last.war.common.connection;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 心跳停止命令：由关闭入口投递。 */
public class StopHeartbeatCommand implements ProcessGlobalCommand {

    private final ServerConnectionStateSink sink;

    /** 构造命令。 */
    public StopHeartbeatCommand(ServerConnectionStateSink sink) {
        this.sink = sink;
    }

    @Override
    public void execute() {
        sink.stopHeartbeatInOwnerThread();
    }
}
