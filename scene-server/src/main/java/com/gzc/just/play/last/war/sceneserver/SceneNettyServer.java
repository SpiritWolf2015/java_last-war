package com.gzc.just.play.last.war.sceneserver;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.handler.FrameworkServerType;
import com.gzc.just.play.last.war.common.handler.MessageHandlerManager;
import com.gzc.just.play.last.war.common.handler.VirtualThreadNettyServer;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.gs.RemoveGateServerCommand;

/**
 * Scene Server 的 Netty 服务器实现，使用虚拟线程处理场景相关请求。
 *
 * <p>端口与 host 由基类 {@code configure(...)} 从启动配置注入，
 * {@link GateServerManager} 由装配入口经 {@code configure(GateServerManager)} 显式注入。
 */
public class SceneNettyServer extends VirtualThreadNettyServer implements SceneNettyServerAccess {

    private static final Logger LOGGER = LoggerFactory.getLogger(SceneNettyServer.class);

    private GateServerManager gateServerManager;

    public SceneNettyServer() {
        LOGGER.info("SceneNettyServer bean is being constructed");
    }

    /** 显式注入 GS 连接管理器，由装配入口调用。 */
    public void configure(GateServerManager gateServerManager) {
        this.gateServerManager = gateServerManager;
    }

    /** 供配置同步服务按发送方分发 CS 下发的配置消息。 */
    @Override
    public MessageHandlerManager getHandlerManager() {
        return framework != null ? framework.getHandlerManager() : null;
    }

    @Override
    protected FrameworkServerType getServerType() {
        return FrameworkServerType.SCENE_SERVER;
    }

    @Override
    protected void onConnectionActive(ChannelHandlerContext ctx) {
        super.onConnectionActive(ctx);
        // Scene Server 特有的连接处理逻辑
        LOGGER.debug("New scene connection from: {}", ctx.channel().remoteAddress());
    }

    @Override
    protected void onConnectionInactive(ChannelHandlerContext ctx) {
        // 如果是 GateServer 的 server-to-server 连接，断开时需要清理路由表
        if (gateServerManager != null) {
            gateServerManager.submitGateCommand(new RemoveGateServerCommand(
                gateServerManager, ctx.channel()));
        }

        super.onConnectionInactive(ctx);
        // Scene Server 特有的连接关闭处理逻辑
        LOGGER.debug("Scene connection closed from: {}", ctx.channel().remoteAddress());
    }
}
