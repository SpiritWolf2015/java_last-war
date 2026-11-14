package com.gzc.just.play.last.war.balanceserver;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.handler.VirtualThreadNettyServer;
import com.gzc.just.play.last.war.common.handler.VirtualThreadServerFramework;

/**
 * Balance Server的Netty服务器实现
 * 使用虚拟线程处理负载均衡请求
 */
public class BalanceNettyServer extends VirtualThreadNettyServer {
    private static final Logger LOGGER = LoggerFactory.getLogger(BalanceNettyServer.class);

    private final int balanceServerPort;

    private final String balanceServerHost;

    /**
     * 构造平衡服 Netty 服务器。
     *
     * @param balanceServerPort 监听端口
     * @param balanceServerHost 监听地址
     */
    public BalanceNettyServer(int balanceServerPort, String balanceServerHost) {
        this.balanceServerPort = balanceServerPort;
        this.balanceServerHost = balanceServerHost;
        LOGGER.info("BalanceNettyServer bean is being constructed");
    }

    @Override
    protected int getNettyPort() {
        return balanceServerPort;
    }

    @Override
    protected String getNettyHost() {
        return balanceServerHost;
    }

    @Override
    protected VirtualThreadServerFramework.ServerType getServerType() {
        return VirtualThreadServerFramework.ServerType.BALANCE_SERVER;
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
