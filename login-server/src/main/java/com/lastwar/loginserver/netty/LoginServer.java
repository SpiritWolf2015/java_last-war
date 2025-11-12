package com.lastwar.loginserver.netty;

import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;
import io.netty.handler.codec.LengthFieldPrepender;
import io.netty.handler.logging.LoggingHandler;

import lombok.extern.slf4j.Slf4j;
import org.slf4j.event.Level;
import io.netty.handler.logging.LogLevel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.util.concurrent.TimeUnit;

/**
 * LoginServer的Netty服务器
 */
@Component
@Slf4j
public class LoginServer {
    @Value("${login.server.port:30001}")
    private int port;
    
    @Value("${login.server.bossThreads:1}")
    private int bossThreads;
    
    @Value("${login.server.workerThreads:4}")
    private int workerThreads;
    
    private EventLoopGroup bossGroup;
    private EventLoopGroup workerGroup;
    private ChannelFuture serverChannelFuture;
    
    @Autowired
    private SimpleLoginServerHandler loginServerHandler;
    
    /**
     * 启动服务器
     */
    @PostConstruct
    public void start() throws InterruptedException {
        log.info("Starting LoginServer on port {}", port);
        
        // 创建事件循环组
        bossGroup = new NioEventLoopGroup(bossThreads);
        workerGroup = new NioEventLoopGroup(workerThreads);
        
        try {
            // 创建并配置服务器引导
            ServerBootstrap bootstrap = new ServerBootstrap();
            bootstrap.group(bossGroup, workerGroup)
                     .channel(NioServerSocketChannel.class)
                     .childHandler(new ChannelInitializer<SocketChannel>() {
                         @Override
                         protected void initChannel(SocketChannel ch) throws Exception {
                             // 添加日志处理器
                             ch.pipeline().addLast(new LoggingHandler(LogLevel.INFO));
                             
                             // 添加编解码器
                             ch.pipeline().addLast(new LengthFieldBasedFrameDecoder(65536, 0, 4, 0, 4));
                             ch.pipeline().addLast(new LengthFieldPrepender(4));
                             
                             // 添加自定义处理器
                             ch.pipeline().addLast(loginServerHandler);
                         }
                     })
                     .option(ChannelOption.SO_BACKLOG, 128)
                     .childOption(ChannelOption.SO_KEEPALIVE, true);
            
            // 绑定端口并启动服务器
            serverChannelFuture = bootstrap.bind(port).sync();
            log.info("LoginServer started successfully on port {}", port);
        } catch (Exception e) {
            log.error("Failed to start LoginServer", e);
            shutdown();
            throw e;
        }
    }
    
    /**
     * 停止服务器
     */
    @PreDestroy
    public void shutdown() {
        log.info("Shutting down LoginServer");
        
        try {
            if (serverChannelFuture != null) {
                serverChannelFuture.channel().close().sync();
            }
        } catch (InterruptedException e) {
            log.error("Error while closing server channel", e);
        }
        
        if (workerGroup != null) {
            workerGroup.shutdownGracefully();
        }
        
        if (bossGroup != null) {
            bossGroup.shutdownGracefully();
        }
        
        log.info("LoginServer shutdown complete");
    }
}