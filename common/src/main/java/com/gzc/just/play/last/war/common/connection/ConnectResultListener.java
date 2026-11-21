package com.gzc.just.play.last.war.common.connection;

import java.util.concurrent.CompletableFuture;

import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelFutureListener;

/** 连接结果监听器：委托宿主处理成功/失败。 */
public class ConnectResultListener implements ChannelFutureListener {
    private final ServerConnectionManager host;

    private final ConnectionServerType serverType;

    private final ServerConfig config;

    private final CompletableFuture<Channel> future;

    public ConnectResultListener(ServerConnectionManager host, ConnectionServerType serverType,
        ServerConfig config, CompletableFuture<Channel> future) {
        this.host = host;
        this.serverType = serverType;
        this.config = config;
        this.future = future;
    }

    @Override
    public void operationComplete(ChannelFuture connectFuture) {
        host.handleConnectResult(connectFuture, serverType, config, future);
    }
}
