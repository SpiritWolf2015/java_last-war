package com.gzc.just.play.last.war.sceneserver;

import io.netty.channel.ChannelHandlerContext;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.common.handler.VirtualThreadNettyServer;
import com.gzc.just.play.last.war.common.handler.VirtualThreadServerFramework;
import com.gzc.just.play.last.war.sceneserver.global.SceneGlobalActorRuntime;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;

/**
 * Scene Server的Netty服务器实现（重构版）
 * 使用虚拟线程处理场景相关请求
 */
@Profile("!test")
@Component("sceneNettyServer")
public class SceneNettyServer extends VirtualThreadNettyServer {

    /** 供配置同步服务按发送方分发 CS 下发的配置消息 */
    public com.gzc.just.play.last.war.common.handler.MessageHandlerManager getHandlerManager() {
        return framework != null ? framework.getHandlerManager() : null;
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(SceneNettyServer.class);

    /** 进程全局 actor：独占跨战斗注册表与路由，仅经命令队列交互。 */
    private final SceneGlobalActorRuntime globalActor = new SceneGlobalActorRuntime();

    @Value("${scene.server.port:50001}")
    private int sceneServerPort;

    @Value("${scene.server.host:127.0.0.1}")
    private String sceneServerHost;

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private GateServerManager gateServerManager;

    public SceneNettyServer() {
        LOGGER.info("SceneNettyServer bean is being constructed");
    }

    /** 启动进程全局 actor（与 Netty 服务器同属启动壳生命周期）。 */
    @PostConstruct
    public void startGlobalActor() {
        globalActor.start();
    }

    /** 停止进程全局 actor。 */
    @PreDestroy
    public void stopGlobalActor() {
        globalActor.shutdown();
    }

    @Override
    protected int getNettyPort() {
        return sceneServerPort;
    }

    @Override
    protected String getNettyHost() {
        return sceneServerHost;
    }

    @Override
    protected VirtualThreadServerFramework.ServerType getServerType() {
        return VirtualThreadServerFramework.ServerType.SCENE_SERVER;
    }

    @Override
    protected void onConnectionActive(ChannelHandlerContext ctx) {
        super.onConnectionActive(ctx);
        // Scene Server特有的连接处理逻辑
        LOGGER.debug("New scene connection from: {}", ctx.channel().remoteAddress());
    }

    @Override
    protected void onConnectionInactive(ChannelHandlerContext ctx) {
        // 如果是 GateServer 的 server-to-server 连接，断开时需要清理路由表
        if (gateServerManager != null && gateServerManager.getGateServerByChannel(ctx.channel()) != null) {
            gateServerManager.removeGateServer(ctx.channel());
        }

        super.onConnectionInactive(ctx);
        // Scene Server特有的连接关闭处理逻辑
        LOGGER.debug("Scene connection closed from: {}", ctx.channel().remoteAddress());
    }
}
