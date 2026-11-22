package com.gzc.just.play.last.war.loginserver;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.handler.FrameworkServerType;
import com.gzc.just.play.last.war.common.handler.VirtualThreadNettyServer;

/**
 * Login Server的Netty服务器实现
 * 使用虚拟线程处理登录请求
 */
public class LoginNettyServer extends VirtualThreadNettyServer {

    private static final Logger LOGGER = LoggerFactory.getLogger(LoginNettyServer.class);

    private int loginServerPort;

    private String loginServerHost;

    @Override
    protected int getNettyPort() {
        return loginServerPort;
    }

    @Override
    protected String getNettyHost() {
        return loginServerHost;
    }

    @Override
    protected FrameworkServerType getServerType() {
        return FrameworkServerType.LOGIN_SERVER;
    }

    @Override
    protected void onConnectionActive(ChannelHandlerContext ctx) {
        super.onConnectionActive(ctx);
        // Login Server特有的连接处理逻辑
        LOGGER.debug("New login connection from: {}", ctx.channel().remoteAddress());
    }

    @Override
    protected void onConnectionInactive(ChannelHandlerContext ctx) {
        super.onConnectionInactive(ctx);
        // Login Server特有的连接关闭处理逻辑
        LOGGER.debug("Login connection closed from: {}", ctx.channel().remoteAddress());
    }
}
