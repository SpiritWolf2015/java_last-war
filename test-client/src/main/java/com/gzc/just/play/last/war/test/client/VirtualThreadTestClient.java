package com.gzc.just.play.last.war.test.client;

import com.gzc.just.play.last.war.common.handler.VirtualThreadServerFramework;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.gc.GCToCS;
import com.gzc.just.play.last.war.protobuf.gs.GSToGC;
import com.gzc.just.play.last.war.test.handler.*;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;
import io.netty.handler.codec.LengthFieldPrepender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.nio.ByteOrder;

/**
 * 虚拟线程测试客户端
 * 使用统一的虚拟线程处理框架进行网络通信
 */
@Component
public class VirtualThreadTestClient {
    private static final Logger logger = LoggerFactory.getLogger(VirtualThreadTestClient.class);
    
    @Value("${test.server.host:127.0.0.1}")
    private String host;
    
    @Value("${test.server.port:40001}")
    private int port;
    
    @Value("${test.client.threads:2}")
    private int clientThreads;
    
    private EventLoopGroup group;
    private Channel channel;
    
    // 虚拟线程处理框架
    private VirtualThreadServerFramework framework;
    
    @PostConstruct
    public void start() {
        logger.info("Starting Virtual Thread Test Client connecting to {}:{}", host, port);
        
        try {
            // 创建虚拟线程处理框架
            framework = new VirtualThreadServerFramework(VirtualThreadServerFramework.ServerType.TEST_CLIENT);
            
            // 初始化消息处理器
            initializeHandlers();
            
            connect();
            
            logger.info("Virtual Thread Test Client connected successfully");
        } catch (Exception e) {
            logger.error("Failed to start Virtual Thread Test Client", e);
        }
    }
    
    @PreDestroy
    public void stop() {
        logger.info("Stopping Virtual Thread Test Client...");
        
        // 停止所有虚拟线程会话
        if (framework != null) {
            framework.stopAllSessions();
        }
        
        disconnect();
        
        logger.info("Virtual Thread Test Client stopped");
    }
    
    /**
     * 初始化消息处理器
     */
    private void initializeHandlers() {
        // 注册测试客户端的消息处理器
        framework.registerHandler(new TestAskRetHandler());
        framework.registerHandler(new TestLoginHandler());
        framework.registerHandler(new TestPingRetHandler());
        framework.registerHandler(new TestReconnectHandler());
        
        logger.info("Initialized {} handlers for Virtual Thread Test Client", framework.getHandlerManager().getHandlerCount());
    }
    
    /**
     * 连接到服务器
     */
    public void connect() throws Exception {
        logger.info("Connecting to {}:{} with virtual thread framework", host, port);
        
        group = new NioEventLoopGroup(clientThreads);
        
        try {
            Bootstrap b = new Bootstrap();
            b.group(group)
             .channel(NioSocketChannel.class)
             .option(ChannelOption.TCP_NODELAY, true)
             .handler(new ChannelInitializer<SocketChannel>() {
                 @Override
                 protected void initChannel(SocketChannel ch) throws Exception {
                     // Add message encoder and decoder for Unity client compatibility
                     ch.pipeline().addLast("decoder", new LengthFieldBasedFrameDecoder(
                             ByteOrder.LITTLE_ENDIAN, 1024*1024, 0, 4, 0, 4, true));
                     ch.pipeline().addLast("encoder", new LengthFieldPrepender(
                             ByteOrder.LITTLE_ENDIAN, 4, 0, false));

                     ch.pipeline().addLast(new VirtualThreadClientHandler());
                 }
             });
            
            channel = b.connect(host, port).sync().channel();
            logger.info("Connected to {}:{} with virtual thread framework", host, port);
        } catch (Exception e) {
            logger.error("Failed to connect to {}:{} with virtual thread framework", host, port, e);
            throw e;
        }
    }
    
    /**
     * 断开连接
     */
    public void disconnect() {
        if (channel != null) {
            channel.close();
        }
        
        if (group != null) {
            group.shutdownGracefully();
        }
    }
    
    /**
     * 发送登录请求
     */
    public void sendLoginRequest(String username, String password, String deviceId) {
        logger.info("Sending login request: username={}, deviceId={}", username, deviceId);
        
        try {
            // Create login request using Protobuf format
            GCToCS.Login loginRequest = GCToCS.Login.newBuilder()
                    .setName(username)
                    .setPasswd(password)
                    .setEquimentid(deviceId)
                    .setSdk(1)
                    .setPlatform(1)
                    .setIpaddress("127.0.0.1")
                    .build();

            NetUtils.sendMsg(channel, 8193, loginRequest); // 8193是eMsgToGSToCSFromGC_AskLogin的ID
        } catch (Exception e) {
            logger.error("Failed to send login request", e);
        }
    }
    
    /**
     * 发送心跳请求
     */
    public void sendHeartbeat() {
        logger.info("Sending heartbeat");
        // 心跳请求可以在这里实现
    }
    
    /**
     * 获取连接状态
     */
    public boolean isConnected() {
        return channel != null && channel.isActive();
    }
    
    /**
     * 获取活跃会话数
     */
    public int getActiveSessionCount() {
        return framework != null ? framework.getActiveSessionCount() : 0;
    }
    
    /**
     * 客户端通道处理器
     */
    private class VirtualThreadClientHandler extends SimpleChannelInboundHandler<io.netty.buffer.ByteBuf> {
        private long sessionId = -1;
        
        @Override
        public void channelActive(ChannelHandlerContext ctx) throws Exception {
            logger.info("Connected to server: {}", ctx.channel().remoteAddress());
            
            // 创建并启动一个专用的虚拟线程会话
            sessionId = framework.startSession(ctx);
            
            super.channelActive(ctx);
        }
        
        @Override
        protected void channelRead0(ChannelHandlerContext ctx, io.netty.buffer.ByteBuf msg) throws Exception {
            int length = msg.readableBytes();
            // 首先读取4个字节的长度位
            int messageId = msg.readIntLE();
            logger.info("Received message from server: messageId={}", messageId);

            // 读取报文内容
            int bodyLen = length - 4;
            byte[] bytes = new byte[bodyLen];
            msg.readBytes(bytes, 0, bodyLen);
            
            // 使用虚拟线程处理框架处理消息
            framework.submitMessage(sessionId, messageId, bytes);
        }
        
        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
            logger.error("Client exception", cause);
            ctx.close();
        }
        
        @Override
        public void channelInactive(ChannelHandlerContext ctx) throws Exception {
            logger.info("Disconnected from server: {}", ctx.channel().remoteAddress());
            
            // 停止虚拟线程会话
            if (sessionId != -1 && framework != null) {
                framework.stopSession(sessionId);
            }
            
            super.channelInactive(ctx);
        }
    }
}