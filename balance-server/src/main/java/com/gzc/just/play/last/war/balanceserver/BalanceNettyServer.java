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
 * Balance Server鐨凬etty鏈嶅姟鍣ㄥ疄鐜
 * 浣跨敤铏氭嫙绾跨▼澶勭悊璐熻浇鍧囪　璇锋眰
 */
@Component
public class BalanceNettyServer extends VirtualThreadNettyServer {
    private static final Logger logger = LoggerFactory.getLogger(BalanceNettyServer.class);
    
    @Override
    protected VirtualThreadServerFramework.ServerType getServerType() {
        return VirtualThreadServerFramework.ServerType.BALANCE_SERVER;
    }
    
    @Override
    protected void initializeHandlers() {
        // 娉ㄥ唽Balance Server鐨勬秷鎭澶勭悊鍣
        framework.registerHandler(new ServerStatusHandler());
        framework.registerHandler(new LoadBalanceHandler());
        framework.registerHandler(new ServerListHandler());
        framework.registerHandler(new HealthCheckHandler());
        
        logger.info("Initialized {} handlers for Balance Server", framework.getHandlerManager().getHandlerCount());
    }
    
    @Override
    protected void onConnectionActive(ChannelHandlerContext ctx) {
        super.onConnectionActive(ctx);
        // Balance Server鐗规湁鐨勮繛鎺ュ勭悊閫昏緫
        logger.debug("New balance connection from: {}", ctx.channel().remoteAddress());
    }
    
    @Override
    protected void onConnectionInactive(ChannelHandlerContext ctx) {
        super.onConnectionInactive(ctx);
        // Balance Server鐗规湁鐨勮繛鎺ュ叧闂澶勭悊閫昏緫
        logger.debug("Balance connection closed from: {}", ctx.channel().remoteAddress());
    }
}