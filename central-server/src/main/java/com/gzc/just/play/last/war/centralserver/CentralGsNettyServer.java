package com.gzc.just.play.last.war.centralserver;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.handler.VirtualThreadNettyServer;
import com.gzc.just.play.last.war.common.handler.VirtualThreadServerFramework;

/**
 * CentralServer 面向 GateServer 的监听端口（对齐 C++ CSKernelCfg.xml 的 GSPort）。
 *
 * C++ 里 CentralServer 开两个端口：SSPort 接 SceneServer、GSPort 接 GateServer，
 * 由此把会话分成 ICSSSInfo / ICSGSInfo 两类，8193 / 8194 这些"同值不同义"的消息
 * 才能按端口天然区分，不需要在单端口上靠候选列表去猜。
 *
 * 这里复用 CENTRAL_SERVER 这个 serverType（远端类型不变），但：
 * - 监听端口取 `central.server.gs-port`
 * - 注册服务名为 `central-server-gs`，让 GateServer 只连这个端口
 * - 入站发送方固定为 GS
 */
@Component("centralGsNettyServer")
public class CentralGsNettyServer extends VirtualThreadNettyServer {

    private static final Logger logger = LoggerFactory.getLogger(CentralGsNettyServer.class);

    @Value("${central.server.gs-port:60002}")
    private int gsPort;

    @Value("${central.server.host:127.0.0.1}")
    private String centralServerHost;

    @Override
    protected int getNettyPort() {
        return gsPort;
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
    protected String getServiceName() {
        return "central-server-gs";
    }

    @Override
    protected MessageHandler.MessagePeer getFixedInboundPeer() {
        return MessageHandler.MessagePeer.GS;
    }

    @Override
    protected void onConnectionActive(ChannelHandlerContext ctx) {
        super.onConnectionActive(ctx);
        logger.debug("New GS connection from: {}", ctx.channel().remoteAddress());
    }

    @Override
    protected void onConnectionInactive(ChannelHandlerContext ctx) {
        super.onConnectionInactive(ctx);
        logger.debug("GS connection closed from: {}", ctx.channel().remoteAddress());
    }
}
