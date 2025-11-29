package com.gzc.just.play.last.war.gateserver;

import com.gzc.just.play.last.war.common.handler.VirtualThreadNettyServer;
import com.gzc.just.play.last.war.common.handler.VirtualThreadServerFramework;
import com.gzc.just.play.last.war.gateserver.handler.*;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Gate Server的Netty服务器实现
 * 使用虚拟线程处理网关服务器请求
 */
@Component
public class GateNettyServer extends VirtualThreadNettyServer {
    private static final Logger logger = LoggerFactory.getLogger(GateNettyServer.class);

    @Value("${gate.server.port:40001}")
    private int gateServerPort;
    
    @Override
    protected int getNettyPort() {
        return gateServerPort;
    }

    @Override
    protected VirtualThreadServerFramework.ServerType getServerType() {
        return VirtualThreadServerFramework.ServerType.GATE_SERVER;
    }
    
    @Override
    protected void initializeHandlers() {
        // 注册Gate Server的消息处理器
        framework.registerHandler(new SimpleLoginHandler());
        framework.registerHandler(new ClientConnectionHandler());
        
        logger.info("Initialized {} handlers for Gate Server", framework.getHandlerManager().getHandlerCount());
    }
    
    @Override
    protected void onConnectionActive(ChannelHandlerContext ctx) {
        super.onConnectionActive(ctx);
        // Gate Server特有的连接处理逻辑
        logger.debug("New gate connection from: {}", ctx.channel().remoteAddress());
    }
    
    @Override
    protected void onConnectionInactive(ChannelHandlerContext ctx) {
        super.onConnectionInactive(ctx);
        // Gate Server特有的连接关闭处理逻辑
        logger.debug("Gate connection closed from: {}", ctx.channel().remoteAddress());
    }
}