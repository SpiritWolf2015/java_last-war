package com.gzc.just.play.last.war.robotclient;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;

/** 机器人入站处理器：把 ChannelInboundHandlerAdapter 匿名内部类改写为具名顶层类。 */
public class RobotChannelInboundHandler extends ChannelInboundHandlerAdapter {

    private final NettyRobotClient client;

    /**
     * 构造处理器。
     *
     * @param client 机器人客户端
     */
    public RobotChannelInboundHandler(NettyRobotClient client) {
        this.client = client;
    }

    @Override
    public void channelActive(ChannelHandlerContext ctx) {
        client.onChannelActive(ctx);
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
        client.onChannelRead(ctx, msg);
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) {
        client.onChannelInactive(ctx);
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        client.onChannelException(ctx, cause);
    }
}
