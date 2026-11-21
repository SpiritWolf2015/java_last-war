package com.gzc.just.play.last.war.robotclient;

import java.util.concurrent.CompletableFuture;

import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelFutureListener;

/** 机器人连接结果监听器：把 addListener 的 lambda 改写为具名 ChannelFutureListener。 */
public class RobotConnectListener implements ChannelFutureListener {

    private final NettyRobotClient client;

    private final String host;

    private final int port;

    private final CompletableFuture<Boolean> future;

    /**
     * 构造监听器。
     *
     * @param client 机器人客户端
     * @param host 目标主机
     * @param port 目标端口
     * @param future 连接结果
     */
    public RobotConnectListener(NettyRobotClient client, String host, int port,
        CompletableFuture<Boolean> future) {
        this.client = client;
        this.host = host;
        this.port = port;
        this.future = future;
    }

    @Override
    public void operationComplete(ChannelFuture channelFuture) {
        client.onConnectComplete(channelFuture, host, port, future);
    }
}
