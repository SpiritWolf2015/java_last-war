package com.gzc.just.play.last.war.balanceserver;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.handler.FrameworkServerType;
import com.gzc.just.play.last.war.common.handler.VirtualThreadNettyServer;

/**
 * Balance Server的Netty服务器实现
 * 使用虚拟线程处理负载均衡请求
 */
public class BalanceNettyServer extends VirtualThreadNettyServer {
    private static final Logger LOGGER = LoggerFactory.getLogger(BalanceNettyServer.class);

    @Override
    protected FrameworkServerType getServerType() {
        return FrameworkServerType.BALANCE_SERVER;
    }

    @Override
    protected void onConnectionActive(ChannelHandlerContext ctx) {
        super.onConnectionActive(ctx);
        // Balance Server特有的连接处理逻辑
        LOGGER.debug("New balance connection from: {}", ctx.channel().remoteAddress());
    }

    @Override
    protected void onConnectionInactive(ChannelHandlerContext ctx) {
        super.onConnectionInactive(ctx);
        // Balance Server特有的连接关闭处理逻辑
        LOGGER.debug("Balance connection closed from: {}", ctx.channel().remoteAddress());
    }
}
