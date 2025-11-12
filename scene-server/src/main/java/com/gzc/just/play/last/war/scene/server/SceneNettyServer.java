package com.gzc.just.play.last.war.scene.server;

import com.gzc.just.play.last.war.common.net.MessageDecoder;
import com.gzc.just.play.last.war.common.net.MessageEncoder;
import com.gzc.just.play.last.war.scene.gs.GateServerHandler;
import com.gzc.just.play.last.war.scene.gs.GateServerInfo;
import com.gzc.just.play.last.war.scene.gs.GateServerManager;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * SceneServer的Netty服务器
 * 用于处理来自GateServer的连接
 */
@Slf4j
@Component
public class SceneNettyServer {
    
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
                            
                            // 使用小端字节序的编解码器
                            pipeline.addLast("decoder", new MessageDecoder());
                            pipeline.addLast("encoder", new MessageEncoder());
                            
                            // 业务处理器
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
     * SceneServer处理器
     */
    private static class SceneServerHandler extends ChannelInboundHandlerAdapter {
        
        private final GateServerManager gateServerManager;
        
        public SceneServerHandler(GateServerManager gateServerManager) {
            this.gateServerManager = gateServerManager;
        }
        
        @Override
        public void channelActive(ChannelHandlerContext ctx) throws Exception {
            log.info("GateServer connected: {}", ctx.channel().remoteAddress());
            
            // 创建GateServer信息对象
            GateServerInfo gateServerInfo = new GateServerInfo();
            gateServerInfo.setServerId(gateServerManager.getGateServers().size() + 1);
            
            // 创建处理器
            GateServerHandler handler = new GateServerHandler(gateServerInfo, gateServerManager);
            
            // 将处理器添加到管道
            ctx.pipeline().replace("handler", "handler", handler);
            
            // 将连接添加到管理器
            gateServerManager.addGateServer(ctx.channel(), gateServerInfo);
        }
        
        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
            log.error("GateServer channel exception", cause);
            ctx.close();
        }
    }
}