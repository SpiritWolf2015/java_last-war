package com.gzc.just.play.last.war.common.connection;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 服务器连接处理器：把 Netty 事件转发给宿主连接管理器。 */
public class ServerConnectionHandler extends SimpleChannelInboundHandler<Object> {
    private static final Logger LOGGER = LoggerFactory.getLogger(ServerConnectionHandler.class);

    private final ServerConnectionManager host;

    private final ConnectionServerType serverType;

    public ServerConnectionHandler(ServerConnectionManager host, ConnectionServerType serverType) {
        this.host = host;
        this.serverType = serverType;
    }

    @Override
    public void channelActive(ChannelHandlerContext ctx) {
        LOGGER.debug("Connection to {} server activated: {}",
            serverType.getName(), ctx.channel().remoteAddress());
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) {
        LOGGER.debug("Connection to {} server inactive: {}",
            serverType.getName(), ctx.channel().remoteAddress());
        host.handleDisconnection(serverType, ctx.channel());
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, Object msg) {
        if (msg instanceof ServerMessage serverMessage) {
            host.handleServerMessage(ctx, serverType, serverMessage);
            return;
        }
        LOGGER.debug("Ignoring unsupported message {} from {} server",
            msg == null ? "null" : msg.getClass().getName(), serverType.getName());
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        LOGGER.error("Exception in connection to {} server", serverType.getName(), cause);
        ctx.close();
    }
}
