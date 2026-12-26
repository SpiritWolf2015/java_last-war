package com.gzc.just.play.last.war.common.connection;

import io.netty.channel.Channel;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 连接成功命令：把 Netty 连接回调线程上的写收口到连接状态 owner 线程。 */
public class ConnectSuccessCommand implements ProcessGlobalCommand {

    private final ServerConnectionStateSink sink;

    private final ConnectionServerType serverType;

    private final ConnectionFsm fsm;

    private final Channel channel;

    /** 构造命令。 */
    public ConnectSuccessCommand(ServerConnectionStateSink sink,
        ConnectionServerType serverType,
        ConnectionFsm fsm,
        Channel channel) {
        this.sink = sink;
        this.serverType = serverType;
        this.fsm = fsm;
        this.channel = channel;
    }

    @Override
    public void execute() {
        sink.onConnectSuccessInOwnerThread(serverType, fsm, channel);
    }
}
