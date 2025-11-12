package com.lastwar.centralserver.netty;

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
import io.netty.handler.logging.LogLevel;
import io.netty.handler.logging.LoggingHandler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.util.concurrent.TimeUnit;

/**
 * CentralServer的Netty服务器
 */
@Component
@Slf4j
public class CentralServer {
    
    @Value("${central.server.port:60001}")
    private int port;
    
    @Value("${central.server.boss-threads:1}")
    private int bossThreads;
    
    @Value("${central.server.worker-threads:4}")
    private int workerThreads;
    
    @Value("${central.server.idle-time:300}")
    private int idleTime;
    
    @Autowired
    private CentralServerHandler centralServerHandler;
    
    private EventLoopGroup bossGroup;
    private EventLoopGroup workerGroup;
    private ChannelFuture serverChannelFuture;
    
    @PostConstruct
    public void start() throws Exception {
        bossGroup = new NioEventLoopGroup(bossThreads);
        workerGroup = new NioEventLoopGroup(workerThreads);
        
        try {
            ServerBootstrap bootstrap = new ServerBootstrap();
            bootstrap.group(bossGroup, workerGroup)
                    .channel(NioServerSocketChannel.class)
                    .option(ChannelOption.SO_BACKLOG, 128)
                    .childOption(ChannelOption.SO_KEEPALIVE, true)
                    .handler(new LoggingHandler(LogLevel.INFO))
                    .childHandler(new ChannelInitializer<SocketChannel>() {
                        @Override
                        protected void initChannel(SocketChannel ch) throws Exception {
                            ch.pipeline()
                                    // 添加日志处理器
                                    .addLast(new LoggingHandler(LogLevel.DEBUG))
                                    // 添加长度字段解码器
                                    .addLast(new LengthFieldBasedFrameDecoder(65536, 0, 4, 0, 4))
                                    // 添加长度字段编码器
                                    .addLast(new LengthFieldPrepender(4))
                                    // 添加消息处理器
                                    .addLast(centralServerHandler);
                        }
                    });
            
            // 绑定端口并启动服务器
            serverChannelFuture = bootstrap.bind(port).sync();
            log.info("CentralServer started on port: {}", port);
        } catch (Exception e) {
            log.error("Failed to start CentralServer", e);
            shutdown();
            throw e;
        }
    }
    
    @PreDestroy
    public void shutdown() {
        if (serverChannelFuture != null) {
            serverChannelFuture.channel().close().syncUninterruptibly();
        }
        
        if (workerGroup != null) {
            workerGroup.shutdownGracefully();
        }
        
        if (bossGroup != null) {
            bossGroup.shutdownGracefully();
        }
        
        log.info("CentralServer stopped");
    }
}