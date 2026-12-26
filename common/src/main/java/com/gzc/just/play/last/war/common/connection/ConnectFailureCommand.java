package com.gzc.just.play.last.war.common.connection;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 连接失败命令：把 Netty 连接回调线程上的写收口到连接状态 owner 线程。 */
public class ConnectFailureCommand implements ProcessGlobalCommand {

    private final ServerConnectionStateSink sink;

    private final ConnectionServerType serverType;

    private final ConnectionFsm fsm;

    private final ServerConfig config;

    /** 构造命令。 */
    public ConnectFailureCommand(ServerConnectionStateSink sink,
        ConnectionServerType serverType,
        ConnectionFsm fsm,
        ServerConfig config) {
        this.sink = sink;
        this.serverType = serverType;
        this.fsm = fsm;
        this.config = config;
    }

    @Override
    public void execute() {
        sink.onConnectFailureInOwnerThread(serverType, fsm, config);
    }
}
