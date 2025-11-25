package com.gzc.just.play.last.war.robot.client;

import com.gzc.just.play.last.war.robot.handler.*;
import com.gzc.just.play.last.war.robot.serializer.*;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.channel.SimpleChannelInboundHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.stereotype.Component;

import java.net.InetSocketAddress;
import java.util.Scanner;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Robot Protocol Client
 * 用于协议测试的机器人客户端
 */
@SpringBootApplication(exclude = {
    org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration.class,
    org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration.class
})
@Import({
        RobotAskRetHandler.class,
        RobotLoginHandler.class,
        RobotPingRetHandler.class,
        RobotReconnectHandler.class,
        RobotMessageDeserializerFactory.class,
        RobotMessageHandler.class
})
public class RobotProtocolClient {
    private static final Logger logger = LoggerFactory.getLogger(RobotProtocolClient.class);

    public static void main(String[] args) {
        try {
            logger.info("Starting Robot Protocol Client...");
            SpringApplication.run(RobotProtocolClient.class, args);
        } catch (Exception e) {
            logger.error("Error running Robot Protocol Client", e);
        }
    }

    @Component
    public static class CommandLineRunnerImpl implements CommandLineRunner {
        @Override
        public void run(String... args) throws Exception {
            final String host = args.length >= 1 ? args[0] : "localhost";
            final int port = args.length >= 2 ? Integer.parseInt(args[1]) : 8080;
            
            logger.info("Connecting to {}:{}...", host, port);
            
            final CountDownLatch latch = new CountDownLatch(1);
            final EventLoopGroup group = new NioEventLoopGroup();
            
            try {
                Bootstrap b = new Bootstrap();
                b.group(group)
                 .channel(NioSocketChannel.class)
                 .remoteAddress(new InetSocketAddress(host, port))
                 .handler(new RobotClientInitializer(latch));
                
                ChannelFuture f = b.connect();
                f.addListener((ChannelFuture future) -> {
                    if (future.isSuccess()) {
                        logger.info("Connected to {}:{}", host, port);
                    } else {
                        logger.error("Connection failed: {}", future.cause().getMessage());
                        latch.countDown();
                    }
                });
                
                latch.await(30, TimeUnit.SECONDS);
                
                Scanner scanner = new Scanner(System.in);
                System.out.println("Robot client is running. Type 'quit' to exit.");
                
                while (true) {
                    String line = scanner.nextLine();
                    if ("quit".equalsIgnoreCase(line)) {
                        break;
                    }
                }
                
            } finally {
                group.shutdownGracefully();
            }
        }
    }
    
    private static class RobotClientInitializer extends ChannelInitializer<SocketChannel> {
        private final CountDownLatch latch;
        
        public RobotClientInitializer(CountDownLatch latch) {
            this.latch = latch;
        }
        
        @Override
        protected void initChannel(SocketChannel ch) throws Exception {
            ChannelPipeline p = ch.pipeline();
            // Add message handler
            p.addLast("handler", new RobotMessageHandler(
                new RobotMessageDeserializerFactory(),
                new RobotLoginHandler(),
                new RobotPingRetHandler(),
                new RobotAskRetHandler(),
                new RobotReconnectHandler()
            ));
            
            // Add connection handler
            p.addLast("connectionHandler", new io.netty.channel.ChannelInboundHandlerAdapter() {
                @Override
                    public void channelActive(ChannelHandlerContext ctx) {
                        logger.info("Connection established with server");
                        latch.countDown();
                    }
                    
                    @Override
                    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
                        logger.error("Exception in connection: {}", cause.getMessage());
                        ctx.close();
                    }
                });
        }
    }
}