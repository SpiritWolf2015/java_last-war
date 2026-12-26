package com.gzc.just.play.last.war.common.connection;

import io.netty.channel.Channel;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 断连命令：把 Netty 连接关闭线程上的写收口到连接状态 owner 线程。 */
public class DisconnectionCommand implements ProcessGlobalCommand {

    private final ServerConnectionStateSink sink;

    private final ConnectionServerType serverType;

    private final Channel channel;

    /** 构造命令。 */
    public DisconnectionCommand(ServerConnectionStateSink sink, ConnectionServerType serverType, Channel channel) {
        this.sink = sink;
        this.serverType = serverType;
        this.channel = channel;
    }

    @Override
    public void execute() {
        sink.handleDisconnectionInOwnerThread(serverType, channel);
    }
}
