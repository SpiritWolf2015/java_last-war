package com.gzc.just.play.last.war.common.handler;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;

/** 服务器通道业务处理器：把 Netty 事件转发给宿主服务器。 */
public class ServerChannelHandler extends SimpleChannelInboundHandler<ByteBuf> {
    private final VirtualThreadNettyServer host;

    public ServerChannelHandler(VirtualThreadNettyServer host) {
        this.host = host;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, ByteBuf msg) throws Exception {
        host.onMessageRead(ctx, msg);
    }

    @Override
    public void channelActive(ChannelHandlerContext ctx) throws Exception {
        host.onConnectionActive(ctx);
        super.channelActive(ctx);
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        host.onConnectionInactive(ctx);
        super.channelInactive(ctx);
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
        host.onExceptionCaught(ctx, cause);
    }
}
