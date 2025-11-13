package com.gzc.just.play.last.war.scene.server;

import com.gzc.just.play.last.war.common.net.MessageDecoder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.gzc.just.play.last.war.common.net.MessageEncoder;
import com.gzc.just.play.last.war.scene.gs.GateServerHandler;
import com.gzc.just.play.last.war.scene.gs.GateServerInfo;
import com.gzc.just.play.last.war.scene.gs.GateServerManager;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * SceneServerçNettyæå¡å?
 * ç¨äºå¤çæ¥èªGateServerçè¿æ?
 */
@Component
public class SceneNettyServer {
    private static final Logger log = LoggerFactory.getLogger(SceneNettyServer.class);

    
    @Value("${scene.server.port:50001}")
    private int port;
    
    @Value("${scene.server.boss-threads:1}")
    private int bossThreads;
    
    @Value("${scene.server.worker-threads:4}")
    private int workerThreads;
    
    @Autowired
    private GateServerManager gateServerManager;
    
    private EventLoopGroup bossGroup;
    private EventLoopGroup workerGroup;
    private Channel serverChannel;
    private final AtomicInteger serverIdCounter = new AtomicInteger(1);
    
    @PostConstruct
    public void start() {
        log.info("Starting SceneServer on port: {}", port);
        
        bossGroup = new NioEventLoopGroup(bossThreads);
        workerGroup = new NioEventLoopGroup(workerThreads);
        
        try {
            ServerBootstrap bootstrap = new ServerBootstrap();
            bootstrap.group(bossGroup, workerGroup)
                    .channel(NioServerSocketChannel.class)
                    .option(ChannelOption.SO_BACKLOG, 1024)
                    .option(ChannelOption.SO_REUSEADDR, true)
                    .childOption(ChannelOption.TCP_NODELAY, true)
                    .childOption(ChannelOption.SO_KEEPALIVE, true)
                    .childHandler(new ChannelInitializer<SocketChannel>() {
                        @Override
                        protected void initChannel(SocketChannel ch) throws Exception {
                            ChannelPipeline pipeline = ch.pipeline();
                            
                            // ä½¿ç¨å°ç«¯å­èåºçç¼è§£ç å¨
                            pipeline.addLast("decoder", new MessageDecoder());
                            pipeline.addLast("encoder", new MessageEncoder());
                            
                            // ä¸å¡å¤çå?
                            pipeline.addLast("handler", new SceneServerHandler(gateServerManager));
                        }
                    });
            
            ChannelFuture future = bootstrap.bind(port).sync();
            serverChannel = future.channel();
            
            log.info("SceneServer started successfully on port: {}", port);
            
        } catch (InterruptedException e) {
            log.error("SceneServer startup interrupted", e);
            Thread.currentThread().interrupt();
            stop();
        } catch (Exception e) {
            log.error("SceneServer startup failed", e);
            stop();
        }
    }
    
    @PreDestroy
    public void stop() {
        log.info("Stopping SceneServer...");
        
        if (serverChannel != null) {
            serverChannel.close();
        }
        
        if (workerGroup != null) {
            workerGroup.shutdownGracefully();
        }
        
        if (bossGroup != null) {
            bossGroup.shutdownGracefully();
        }
        
        log.info("SceneServer stopped");
    }
    
    /**
     * SceneServerå¤çå?
     */
    private static class SceneServerHandler extends ChannelInboundHandlerAdapter {
        
        private final GateServerManager gateServerManager;
        
        public SceneServerHandler(GateServerManager gateServerManager) {
            this.gateServerManager = gateServerManager;
        }
        
        @Override
        public void channelActive(ChannelHandlerContext ctx) throws Exception {
            log.info("GateServer connected: {}", ctx.channel().remoteAddress());
            
            // åå»ºGateServerä¿¡æ¯å¯¹è±¡
            GateServerInfo gateServerInfo = new GateServerInfo();
            gateServerInfo.setServerId(gateServerManager.getGateServers().size() + 1);
            
            // åå»ºå¤çå?
            GateServerHandler handler = new GateServerHandler(gateServerInfo, gateServerManager);
            
            // å°å¤çå¨æ·»å å°ç®¡é?
            ctx.pipeline().replace("handler", "handler", handler);
            
            // å°è¿æ¥æ·»å å°ç®¡çå?
            gateServerManager.addGateServer(ctx.channel(), gateServerInfo);
        }
        
        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
            log.error("GateServer channel exception", cause);
            ctx.close();
        }
    }
}
