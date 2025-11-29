package com.gzc.just.play.last.war.balanceserver;

import com.gzc.just.play.last.war.common.handler.VirtualThreadNettyServer;
import com.gzc.just.play.last.war.common.handler.VirtualThreadServerFramework;
import com.gzc.just.play.last.war.balanceserver.handler.*;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Balance Server的Netty服务器实现
 * 使用虚拟线程处理负载均衡请求
 */
@Component("balance-balanceNettyServer")
public class BalanceNettyServer extends VirtualThreadNettyServer {
    private static final Logger logger = LoggerFactory.getLogger(BalanceNettyServer.class);
    
    @Value("${balance.server.port:7001}")
    private int balanceServerPort;
    
    @Override
    protected int getNettyPort() {
        return balanceServerPort;
    }
    
    @Override
    protected VirtualThreadServerFramework.ServerType getServerType() {
        return VirtualThreadServerFramework.ServerType.BALANCE_SERVER;
    }
    
    @Override
    protected void initializeHandlers() {
        // 注册Balance Server的消息处理器
        framework.registerHandler(new ServerStatusHandler());
        framework.registerHandler(new LoadBalanceHandler());
        framework.registerHandler(new ServerListHandler());
        framework.registerHandler(new HealthCheckHandler());
        
        logger.info("Initialized {} handlers for Balance Server", framework.getHandlerManager().getHandlerCount());
    }
    
    @Override
    protected void onConnectionActive(ChannelHandlerContext ctx) {
        super.onConnectionActive(ctx);
        // Balance Server特有的连接处理逻辑
        logger.debug("New balance connection from: {}", ctx.channel().remoteAddress());
    }
    
    @Override
    protected void onConnectionInactive(ChannelHandlerContext ctx) {
        super.onConnectionInactive(ctx);
        // Balance Server特有的连接关闭处理逻辑
        logger.debug("Balance connection closed from: {}", ctx.channel().remoteAddress());
    }
}
