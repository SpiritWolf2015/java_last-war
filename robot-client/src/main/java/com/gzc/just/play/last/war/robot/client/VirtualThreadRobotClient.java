package com.gzc.just.play.last.war.robot.client;

import com.gzc.just.play.last.war.robot.handler.*;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.channel.ChannelInboundHandlerAdapter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.*;

/**
 * Virtual Thread Robot Client
 * 使用虚拟线程处理的机器人客户端
 */
@Service
public class VirtualThreadRobotClient {
    private static final Logger logger = LoggerFactory.getLogger(VirtualThreadRobotClient.class);
    
    private final EventLoopGroup eventLoopGroup;
    private final ExecutorService virtualExecutor;
    private final ExecutorService ioExecutor;
    private volatile boolean running = false;
    
    public VirtualThreadRobotClient() {
        this.eventLoopGroup = new NioEventLoopGroup();
        this.virtualExecutor = Executors.newVirtualThreadPerTaskExecutor();
        this.ioExecutor = Executors.newFixedThreadPool(4);
    }
    
    public void start(String host, int port, int robotCount) throws Exception {
        logger.info("Starting Virtual Thread Robot Client with {} robots on {}:{}", robotCount, host, port);
        running = true;
        
        List<CompletableFuture<Void>> futures = new CopyOnWriteArrayList<>();
        
        for (int i = 0; i < robotCount; i++) {
            final int robotIndex = i;
            CompletableFuture<Void> future = CompletableFuture.runAsync(() -> {
                try {
                    startRobot(host, port, robotIndex);
                } catch (Exception e) {
                    logger.error("Error in robot {}: {}", robotIndex, e.getMessage());
                }
            }, virtualExecutor);
            
            futures.add(future);
        }
        
        // Wait for all robots to complete
        CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]))
                .thenRun(() -> logger.info("All robot clients completed"))
                .join();
    }
    
    private void startRobot(String host, int port, int robotIndex) throws Exception {
        logger.info("Starting robot {} connection to {}:{}", robotIndex, host, port);
        
        Bootstrap b = new Bootstrap();
        b.group(eventLoopGroup)
         .channel(NioSocketChannel.class)
         .remoteAddress(new InetSocketAddress(host, port))
         .handler(new RobotClientChannelInitializer(robotIndex));
        
        ChannelFuture f = b.connect();
        f.addListener((ChannelFuture future) -> {
            if (future.isSuccess()) {
                Channel channel = future.channel();
                logger.info("Robot {} connected to {}:{}", robotIndex, host, port);
                
                // Schedule periodic tasks for this robot
                schedulePeriodicTasks(channel, robotIndex);
            } else {
                logger.error("Robot {} connection failed: {}", robotIndex, future.cause().getMessage());
            }
        });
        
        // Wait until shutdown
        while (running) {
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }
    
    private void schedulePeriodicTasks(Channel channel, int robotIndex) {
        // Schedule ping every 30 seconds
        ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1);
        
        scheduler.scheduleAtFixedRate(() -> {
            if (channel.isActive()) {
                channel.writeAndFlush("PING");
                logger.debug("Robot {} sent ping", robotIndex);
            }
        }, 30, 30, TimeUnit.SECONDS);
        
        // Schedule random actions
        scheduler.scheduleAtFixedRate(() -> {
            if (channel.isActive()) {
                performRandomAction(channel, robotIndex);
            }
        }, 10, 10, TimeUnit.SECONDS);
    }
    
    private void performRandomAction(Channel channel, int robotIndex) {
        // Simple random actions for demonstration
        double random = Math.random();
        
        if (random < 0.2) {
            // 20% chance to ask a question
            channel.writeAndFlush("ASK Random question from robot " + robotIndex);
            logger.debug("Robot {} sent ask request", robotIndex);
        } else if (random < 0.4) {
            // 20% chance to reconnect
            channel.writeAndFlush("RECONNECT");
            logger.debug("Robot {} sent reconnect request", robotIndex);
        }
        // 60% chance to do nothing
    }
    
    public void stop() {
        logger.info("Stopping Virtual Thread Robot Client...");
        running = false;
        
        virtualExecutor.shutdown();
        ioExecutor.shutdown();
        
        try {
            if (!virtualExecutor.awaitTermination(10, TimeUnit.SECONDS)) {
                logger.warn("Virtual executor did not terminate in 10 seconds");
            }
            
            if (!ioExecutor.awaitTermination(10, TimeUnit.SECONDS)) {
                logger.warn("IO executor did not terminate in 10 seconds");
            }
            
            eventLoopGroup.shutdownGracefully().sync();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            logger.error("Interrupted while stopping robot client", e);
        }
        
        logger.info("Virtual Thread Robot Client stopped");
    }
    
    private static class RobotClientChannelInitializer extends ChannelInitializer<SocketChannel> {
        private final int robotIndex;
        
        public RobotClientChannelInitializer(int robotIndex) {
            this.robotIndex = robotIndex;
        }
        
        @Override
        protected void initChannel(SocketChannel ch) throws Exception {
            ChannelPipeline p = ch.pipeline();
            
            // Add message handler
            p.addLast("handler", new com.gzc.just.play.last.war.robot.handler.RobotMessageHandler(
                new com.gzc.just.play.last.war.robot.serializer.RobotMessageDeserializerFactory(),
                new com.gzc.just.play.last.war.robot.handler.RobotLoginHandler(),
                new com.gzc.just.play.last.war.robot.handler.RobotPingRetHandler(),
                new com.gzc.just.play.last.war.robot.handler.RobotAskRetHandler(),
                new com.gzc.just.play.last.war.robot.handler.RobotReconnectHandler()
            ));
            
            // Add connection handler with robot-specific logging
            p.addLast("connectionHandler", new ChannelInboundHandlerAdapter() {
                @Override
                public void channelActive(ChannelHandlerContext ctx) {
                    logger.info("Robot {} connection established with server", robotIndex);
                }
                
                @Override
                public void channelRead(ChannelHandlerContext ctx, Object msg) {
                    logger.debug("Robot {} received: {}", robotIndex, msg);
                }
                
                @Override
                public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
                    logger.error("Robot {} connection error: {}", robotIndex, cause.getMessage());
                    ctx.close();
                }
            });
        }
    }
}