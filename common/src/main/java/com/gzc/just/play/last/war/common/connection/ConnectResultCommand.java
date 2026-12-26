package com.gzc.just.play.last.war.common.connection;

import java.util.concurrent.CompletableFuture;

import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 连接结果命令：把 Netty 连接回调线程上的写收口到连接状态 owner 线程。 */
public class ConnectResultCommand implements ProcessGlobalCommand {

    private final ServerConnectionStateSink sink;

    private final ChannelFuture connectFuture;

    private final ConnectionServerType serverType;

    private final ServerConfig config;

    private final CompletableFuture<Channel> future;

    /** 构造命令。 */
    public ConnectResultCommand(ServerConnectionStateSink sink,
        ChannelFuture connectFuture,
        ConnectionServerType serverType,
        ServerConfig config,
        CompletableFuture<Channel> future) {
        this.sink = sink;
        this.connectFuture = connectFuture;
        this.serverType = serverType;
        this.config = config;
        this.future = future;
    }

    @Override
    public void execute() {
        sink.handleConnectResultInOwnerThread(connectFuture, serverType, config, future);
    }
}
