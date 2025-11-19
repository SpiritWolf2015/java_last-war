package com.gzc.just.play.last.war.centralserver;

import com.gzc.just.play.last.war.common.handler.VirtualThreadNettyServer;
import com.gzc.just.play.last.war.common.handler.VirtualThreadServerFramework;
import com.gzc.just.play.last.war.centralserver.handler.*;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Central Server的Netty服务器实现
 * 使用虚拟线程处理中心服务器请求
 */
@Component
public class CentralNettyServer extends VirtualThreadNettyServer {
    private static final Logger logger = LoggerFactory.getLogger(CentralNettyServer.class);
    
    @Override
    protected VirtualThreadServerFramework.ServerType getServerType() {
        return VirtualThreadServerFramework.ServerType.CENTRAL_SERVER;
    }
    
    @Override
    protected void initializeHandlers() {
        // 注册Central Server的消息处理器
        framework.registerHandler(new ServerStatusHandler());
        framework.registerHandler(new UserMessageHandler());
        framework.registerHandler(new MatchmakingHandler());
        framework.registerHandler(new RankingHandler());
        
        logger.info("Initialized {} handlers for Central Server", framework.getHandlerManager().getHandlerCount());
    }
    
    @Override
    protected void onConnectionActive(ChannelHandlerContext ctx) {
        super.onConnectionActive(ctx);
        // Central Server特有的连接处理逻辑
        logger.debug("New central connection from: {}", ctx.channel().remoteAddress());
    }
    
    @Override
    protected void onConnectionInactive(ChannelHandlerContext ctx) {
        super.onConnectionInactive(ctx);
        // Central Server特有的连接关闭处理逻辑
        logger.debug("Central connection closed from: {}", ctx.channel().remoteAddress());
    }
}