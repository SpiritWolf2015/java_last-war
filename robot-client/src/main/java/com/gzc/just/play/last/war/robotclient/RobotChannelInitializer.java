package com.gzc.just.play.last.war.robotclient;

import io.netty.channel.ChannelInitializer;
import io.netty.channel.socket.SocketChannel;

/** 机器人 channel 初始化器：把 ChannelInitializer 匿名内部类改写为具名顶层类。 */
public class RobotChannelInitializer extends ChannelInitializer<SocketChannel> {

    private final NettyRobotClient client;

    /**
     * 构造初始化器。
     *
     * @param client 机器人客户端
     */
    public RobotChannelInitializer(NettyRobotClient client) {
        this.client = client;
    }

    @Override
    protected void initChannel(SocketChannel ch) {
        client.initChannelPipeline(ch);
    }
}
