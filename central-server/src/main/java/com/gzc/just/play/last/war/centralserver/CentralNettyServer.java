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

 * Central Server鐨凬etty鏈嶅姟鍣ㄥ疄鐜

 * 浣跨敤铏氭嫙绾跨▼澶勭悊涓蹇冩湇鍔″櫒璇锋眰

 */

@Component("central-centralNettyServer")
public class CentralNettyServer extends VirtualThreadNettyServer {

    private static final Logger logger = LoggerFactory.getLogger(CentralNettyServer.class);

    @Value("${central.server.port:6001}")
    private int centralServerPort;
    
    @Value("${central.server.host:127.0.0.1}")
    private String centralServerHost;

    @Override
    protected int getNettyPort() {
        return centralServerPort;
    }
    
    @Override
    protected String getNettyHost() {
        return centralServerHost;
    }

    @Override

    protected VirtualThreadServerFramework.ServerType getServerType() {

        return VirtualThreadServerFramework.ServerType.CENTRAL_SERVER;

    }

    

    @Override

    protected void initializeHandlers() {

        // 娉ㄥ唽Central Server鐨勬秷鎭澶勭悊鍣

        framework.registerHandler(new ServerStatusHandler());

        framework.registerHandler(new UserMessageHandler());

        framework.registerHandler(new MatchmakingHandler());

        framework.registerHandler(new RankingHandler());

        

        logger.info("Initialized {} handlers for Central Server", framework.getHandlerManager().getHandlerCount());

    }

    

    @Override

    protected void onConnectionActive(ChannelHandlerContext ctx) {

        super.onConnectionActive(ctx);

        // Central Server鐗规湁鐨勮繛鎺ュ勭悊閫昏緫

        logger.debug("New central connection from: {}", ctx.channel().remoteAddress());

    }

    

    @Override

    protected void onConnectionInactive(ChannelHandlerContext ctx) {

        super.onConnectionInactive(ctx);

        // Central Server鐗规湁鐨勮繛鎺ュ叧闂澶勭悊閫昏緫

        logger.debug("Central connection closed from: {}", ctx.channel().remoteAddress());

    }

}