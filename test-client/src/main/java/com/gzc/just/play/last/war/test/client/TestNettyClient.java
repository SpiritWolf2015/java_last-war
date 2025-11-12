package com.gzc.just.play.last.war.test.client;

import com.gzc.just.play.last.war.common.message.Message;
import com.gzc.just.play.last.war.common.message.MessageConstants;
import com.gzc.just.play.last.war.common.net.MessageDecoder;
import com.gzc.just.play.last.war.common.net.MessageEncoder;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.timeout.IdleStateHandler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 测试客户端的Netty连接器
 */
@Slf4j
@Component
public class TestNettyClient {
    
    @Value("${gate.server.host:127.0.0.1}")
    private String host;
    
    @Value("${gate.server.port:40001}")
    private int port;
    
    @Autowired
    private MessageHandler messageHandler;
    
    private EventLoopGroup group;
    private Channel channel;
    private final AtomicInteger sequenceId = new AtomicInteger(0);
    
    public Channel getChannel() {
        return channel;
    }
    
    @PostConstruct
    public void connect() {
        group = new NioEventLoopGroup();
        
        try {
            Bootstrap bootstrap = new Bootstrap();
            bootstrap.group(group)
                    .channel(NioSocketChannel.class)
                    .option(ChannelOption.TCP_NODELAY, true)
                    .option(ChannelOption.SO_KEEPALIVE, true)
                    .handler(new ChannelInitializer<SocketChannel>() {
                        @Override
                        protected void initChannel(SocketChannel ch) throws Exception {
                            ChannelPipeline pipeline = ch.pipeline();
                            
                            // 空闲状态检测
                            pipeline.addLast(new IdleStateHandler(0, 0, 60, TimeUnit.SECONDS));
                            
                            // 消息编解码器
                            pipeline.addLast("decoder", new MessageDecoder());
                            pipeline.addLast("encoder", new MessageEncoder());
                            
                            // 业务处理器
                            pipeline.addLast("handler", new TestClientHandler());
                        }
                    });
            
            ChannelFuture future = bootstrap.connect(host, port).sync();
            channel = future.channel();
            
            log.info("Test client connected to {}:{}", host, port);
            
            // 发送心跳
            startHeartbeat();
            
        } catch (InterruptedException e) {
            log.error("Test client connection interrupted", e);
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.error("Test client connection failed", e);
            disconnect();
        }
    }
    
    @PreDestroy
    public void disconnect() {
        stopHeartbeat();
        
        if (channel != null) {
            channel.close();
        }
        
        if (group != null) {
            group.shutdownGracefully();
        }
        
        log.info("Test client disconnected");
    }
    
    /**
     * 发送消息
     */
    public boolean sendMessage(int messageId, byte[] body) {
        if (channel == null || !channel.isActive()) {
            log.warn("Channel is not active, cannot send message: {}", messageId);
            return false;
        }
        
        Message message = new Message(messageId, body);
        message.getHeader().setSequence(sequenceId.incrementAndGet());
        
        ChannelFuture future = channel.writeAndFlush(message);
        future.addListener((ChannelFutureListener) channelFuture -> {
            if (channelFuture.isSuccess()) {
                log.debug("Message sent successfully: messageId={}", messageId);
            } else {
                log.error("Failed to send message: messageId={}", messageId, channelFuture.cause());
            }
        });
        
        return true;
    }
    
    /**
     * 发送心跳
     */
    private void startHeartbeat() {
        Thread heartbeatThread = new Thread(() -> {
            while (channel != null && channel.isActive()) {
                try {
                    sendMessage(MessageConstants.CG_HEARTBEAT, null);
                    Thread.sleep(30000); // 30秒发送一次心跳
                } catch (InterruptedException e) {
                    log.info("Heartbeat thread interrupted");
                    Thread.currentThread().interrupt();
                    break;
                } catch (Exception e) {
                    log.error("Error sending heartbeat", e);
                }
            }
        });
        
        heartbeatThread.setName("TestClient-Heartbeat");
        heartbeatThread.setDaemon(true);
        heartbeatThread.start();
    }
    
    /**
     * 停止心跳
     */
    private void stopHeartbeat() {
        // 心跳线程会在断开连接后自动退出
    }
    
    /**
     * 测试客户端处理器
     */
    class TestClientHandler extends SimpleChannelInboundHandler<Message> {
        @Override
        public void channelActive(ChannelHandlerContext ctx) throws Exception {
            log.info("Connected to server: {}", ctx.channel().remoteAddress());
            
            // 连接成功后发送登录消息
            messageHandler.handleConnected();
        }
        
        @Override
        protected void channelRead0(ChannelHandlerContext ctx, Message message) throws Exception {
            log.debug("Received message: messageId={}, length={}", 
                     message.getMessageId(), message.getLength());
            
            // 将消息交给消息处理器处理
            messageHandler.handleMessage(message);
        }
        
        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
            log.error("Channel exception", cause);
            ctx.close();
        }
        
        @Override
        public void channelInactive(ChannelHandlerContext ctx) throws Exception {
            log.info("Disconnected from server: {}", ctx.channel().remoteAddress());
            messageHandler.handleDisconnected();
        }
        
        @Override
        public void userEventTriggered(ChannelHandlerContext ctx, Object evt) throws Exception {
            if (evt instanceof io.netty.handler.timeout.IdleStateEvent) {
                io.netty.handler.timeout.IdleStateEvent event = (io.netty.handler.timeout.IdleStateEvent) evt;
                if (event.state() == io.netty.handler.timeout.IdleState.WRITER_IDLE ||
                    event.state() == io.netty.handler.timeout.IdleState.ALL_IDLE) {
                    // 发送心跳
                    sendMessage(MessageConstants.CG_HEARTBEAT, null);
                }
            }
        }
    }
}