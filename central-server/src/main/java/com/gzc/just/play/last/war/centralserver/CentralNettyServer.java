package com.gzc.just.play.last.war.centralserver;

import com.gzc.just.play.last.war.common.handler.VirtualThreadNettyServer;
import com.gzc.just.play.last.war.common.handler.VirtualThreadServerFramework;
import com.gzc.just.play.last.war.centralserver.handler.*;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

/**
 * Central Server的Netty服务器实现
 * 使用虚拟线程处理中心服务器请求
 */
@Component("centralNettyServer")
public class CentralNettyServer extends VirtualThreadNettyServer {

    private static final Logger logger = LoggerFactory.getLogger(CentralNettyServer.class);

    @Value("${central.server.port:60001}")
    private int centralServerPort;

    
    @Value("${central.server.host:127.0.0.1}")
    private String centralServerHost;

    @Autowired
    private ApplicationContext applicationContext;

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

    /**
     * 本端口对齐 C++ 的 SSPort：只承载 SceneServer 的会话（ICSSSInfo），入站发送方固定为 SS。
     * GateServer 走 {@link CentralGsNettyServer}（GSPort，固定 GS）。
     */
    @Override
    protected com.gzc.just.play.last.war.common.annotation.MessageHandler.MessagePeer getFixedInboundPeer() {
        return com.gzc.just.play.last.war.common.annotation.MessageHandler.MessagePeer.SS;
    }

    @Override
    protected void onConnectionActive(ChannelHandlerContext ctx) {
        super.onConnectionActive(ctx);
        logger.debug("New central connection from: {}", ctx.channel().remoteAddress());
    }
    
    @Override
    protected void onConnectionInactive(ChannelHandlerContext ctx) {
        super.onConnectionInactive(ctx);
        logger.debug("Central connection closed from: {}", ctx.channel().remoteAddress());
    }
}