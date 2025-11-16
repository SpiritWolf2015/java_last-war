package com.gzc.just.play.last.war.gateserver;

import com.gzc.just.play.last.war.common.net.MessageDecoder;
import com.gzc.just.play.last.war.common.net.MessageEncoder;
import com.gzc.just.play.last.war.gateserver.handler.ClientConnectionHandler;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;
import io.netty.handler.codec.LengthFieldPrepender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.nio.ByteOrder;

/**
 * Netty server for the gate server.
 * Handles connections from Unity clients.
 */
@Component
public class GateNettyServer {
    private static final Logger logger = LoggerFactory.getLogger(GateNettyServer.class);

    @Value("${gate.server.port:40001}")
    private int port;

    @Value("${gate.server.boss-threads:1}")
    private int bossThreads;

    @Value("${gate.server.worker-threads:4}")
    private int workerThreads;

    @Value("${gate.server.idle-time:300}")
    private int idleTime;

    private EventLoopGroup bossGroup;
    private EventLoopGroup workerGroup;
    private Channel serverChannel;

    @PostConstruct
    public void start() {
        logger.info("Starting Gate Server on port: {}", port);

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
                    .childOption(ChannelOption.SO_RCVBUF, 65536)
                    .childOption(ChannelOption.SO_SNDBUF, 65536)
                    .childHandler(new ChannelInitializer<SocketChannel>() {
                        @Override
                        protected void initChannel(SocketChannel ch) throws Exception {
                            ChannelPipeline pipeline = ch.pipeline();

                            // Add idle state handler to detect disconnected clients
//                            pipeline.addLast("idleStateHandler",
//                                new io.netty.handler.timeout.IdleStateHandler(0, 0, idleTime));

                            // Add message encoder and decoder for Unity client compatibility
                            pipeline.addLast("decoder", new LengthFieldBasedFrameDecoder(ByteOrder.LITTLE_ENDIAN,1024*1024, 0, 4, 0,4, true));
                            pipeline.addLast("encoder", new LengthFieldPrepender(ByteOrder.LITTLE_ENDIAN, 4,0, false));

                            // Add our message handler
                            pipeline.addLast("handler", new ClientConnectionHandler());
                        }
                    });

            ChannelFuture future = bootstrap.bind(port).sync();
            serverChannel = future.channel();

            logger.info("Gate Server started successfully on port: {}", port);

        } catch (InterruptedException e) {
            logger.error("Gate Server startup interrupted", e);
            Thread.currentThread().interrupt();
            stop();
        } catch (Exception e) {
            logger.error("Gate Server startup failed", e);
            stop();
        }
    }

    @PreDestroy
    public void stop() {
        logger.info("Stopping Gate Server...");

        if (serverChannel != null) {
            serverChannel.close();
        }

        if (workerGroup != null) {
            workerGroup.shutdownGracefully();
        }

        if (bossGroup != null) {
            bossGroup.shutdownGracefully();
        }

        logger.info("Gate Server stopped");
    }
}