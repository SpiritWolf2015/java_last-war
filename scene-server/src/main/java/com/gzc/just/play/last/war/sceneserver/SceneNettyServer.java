package com.gzc.just.play.last.war.sceneserver;

import com.gzc.just.play.last.war.common.handler.VirtualThreadNettyServer;
import com.gzc.just.play.last.war.common.handler.VirtualThreadServerFramework;
import com.gzc.just.play.last.war.sceneserver.handler.*;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Scene Server的Netty服务器实现（重构版）
 * 使用虚拟线程处理场景相关请求
 */
@Component
public class SceneNettyServer extends VirtualThreadNettyServer {
    private static final Logger logger = LoggerFactory.getLogger(SceneNettyServer.class);
    
    @Value("${scene.server.port:50001}")
    private int sceneServerPort;
    
    @Override
    protected int getNettyPort() {
        return sceneServerPort;
    }
    
    @Override
    protected VirtualThreadServerFramework.ServerType getServerType() {
        return VirtualThreadServerFramework.ServerType.SCENE_SERVER;
    }
    
    @Override
    protected void initializeHandlers() {
        // 注册Scene Server的消息处理器
        framework.registerHandler(new CreateBattleHandler());
        framework.registerHandler(new JoinBattleHandler());
        framework.registerHandler(new LeaveBattleHandler());
        framework.registerHandler(new StartBattleHandler());
        framework.registerHandler(new BattleActionHandler());
        framework.registerHandler(new BattleListHandler());
        framework.registerHandler(new PlayerStatusHandler());
        
        logger.info("Initialized {} handlers for Scene Server", framework.getHandlerManager().getHandlerCount());
    }
    
    @Override
    protected void onConnectionActive(ChannelHandlerContext ctx) {
        super.onConnectionActive(ctx);
        // Scene Server特有的连接处理逻辑
        logger.debug("New scene connection from: {}", ctx.channel().remoteAddress());
    }
    
    @Override
    protected void onConnectionInactive(ChannelHandlerContext ctx) {
        super.onConnectionInactive(ctx);
        // Scene Server特有的连接关闭处理逻辑
        logger.debug("Scene connection closed from: {}", ctx.channel().remoteAddress());
    }
}