package com.gzc.just.play.last.war.gate.server;

import com.gzc.just.play.last.war.common.message.Message;
import com.gzc.just.play.last.war.common.net.MessageDecoder;
import com.gzc.just.play.last.war.common.net.MessageEncoder;
import com.gzc.just.play.last.war.gate.handler.ClientMessageHandler;
import com.gzc.just.play.last.war.gate.router.MessageRouter;
import com.gzc.just.play.last.war.gate.session.ClientSession;
import com.gzc.just.play.last.war.gate.session.SessionManager;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.timeout.IdleStateHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.util.concurrent.TimeUnit;

/**
 * GateServer的Netty服务器
 */
@Component
public class GateNettyServer {
    private static final Logger log = LoggerFactory.getLogger(GateNettyServer.class);
    
    @Value("${gate.server.port:40001}")
    private int port;
    
    @Value("${gate.server.boss-threads:1}")
    private int bossThreads;
    
    @Value("${gate.server.worker-threads:4}")
    private int workerThreads;
    
    @Value("${gate.server.idle-time:300}")
    private int idleTime; // 秒
    
    @Autowired
    private SessionManager sessionManager;
    
    @Autowired
    private MessageRouter messageRouter;
    
    private EventLoopGroup bossGroup;
    private EventLoopGroup workerGroup;
    private Channel serverChannel;
    
    @PostConstruct
    public void start() {
        bossGroup = new NioEventLoopGroup(bossThreads);
        workerGroup = new NioEventLoopGroup(workerThreads);
        
        try {
            ServerBootstrap bootstrap = new ServerBootstrap();
            bootstrap.group(bossGroup, workerGroup)
                    .channel(NioServerSocketChannel.class)
                    .option(ChannelOption.SO_BACKLOG, 128)
                    .childOption(ChannelOption.TCP_NODELAY, true)
                    .childOption(ChannelOption.SO_KEEPALIVE, true)
                    .childHandler(new ChannelInitializer<SocketChannel>() {
                        @Override
                        protected void initChannel(SocketChannel ch) throws Exception {
                            ChannelPipeline pipeline = ch.pipeline();
                            
                            // 空闲状态检测
                            pipeline.addLast(new IdleStateHandler(idleTime, 0, 0, TimeUnit.SECONDS));
                            
                            // 消息编解码器
                            pipeline.addLast("decoder", new MessageDecoder());
                            pipeline.addLast("encoder", new MessageEncoder());
                            
                            // 心跳处理器
                            pipeline.addLast("heartbeat", new HeartbeatHandler());
                            
                            // 业务处理器
                            pipeline.addLast("handler", new GateServerHandler());
                        }
                    });
            
            ChannelFuture future = bootstrap.bind(port).sync();
            serverChannel = future.channel();
            
            log.info("GateServer started on port: {}", port);
        } catch (InterruptedException e) {
            log.error("GateServer startup interrupted", e);
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.error("GateServer startup failed", e);
            stop();
        }
    }
    
    @PreDestroy
    public void stop() {
        if (serverChannel != null) {
            serverChannel.close();
        }
        
        if (workerGroup != null) {
            workerGroup.shutdownGracefully();
        }
        
        if (bossGroup != null) {
            bossGroup.shutdownGracefully();
        }
        
        log.info("GateServer stopped");
    }
    
    /**
     * 心跳处理器
     */
    class HeartbeatHandler extends ChannelInboundHandlerAdapter {
        @Override
        public void userEventTriggered(ChannelHandlerContext ctx, Object evt) throws Exception {
            if (evt instanceof io.netty.handler.timeout.IdleStateEvent) {
                io.netty.handler.timeout.IdleStateEvent event = (io.netty.handler.timeout.IdleStateEvent) evt;
                if (event.state() == io.netty.handler.timeout.IdleState.READER_IDLE) {
                    log.info("Client idle, closing connection: {}", ctx.channel().remoteAddress());
                    ctx.close();
                }
            } else {
                super.userEventTriggered(ctx, evt);
            }
        }
    }
    
    /**
     * GateServer业务处理器
     */
    class GateServerHandler extends SimpleChannelInboundHandler<Message> {
        @Override
        public void channelActive(ChannelHandlerContext ctx) throws Exception {
            // 创建客户端会话
            ClientSession session = sessionManager.createClientSession(ctx.channel());
            
            log.info("Client connected: sessionId={}, remoteAddress={}", 
                    session.getSessionId(), ctx.channel().remoteAddress());
        }
        
        @Override
        protected void channelRead0(ChannelHandlerContext ctx, Message message) throws Exception {
            // 获取客户端会话
            ClientSession session = sessionManager.getClientSessionByChannel(ctx.channel());
            if (session == null) {
                log.warn("No session found for channel: {}", ctx.channel().remoteAddress());
                return;
            }
            
            // 路由消息
            messageRouter.handleClientMessage(session, message);
        }
        
        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
            log.error("Channel exception: {}", ctx.channel().remoteAddress(), cause);
            ctx.close();
        }
        
        @Override
        public void channelInactive(ChannelHandlerContext ctx) throws Exception {
            ClientSession session = sessionManager.getClientSessionByChannel(ctx.channel());
            if (session != null) {
                log.info("Client disconnected: sessionId={}, username={}", 
                        session.getSessionId(), session.getUsername());
                sessionManager.removeSessionByChannel(ctx.channel());
            } else {
                log.info("Unknown client disconnected: {}", ctx.channel().remoteAddress());
            }
        }
    }
}