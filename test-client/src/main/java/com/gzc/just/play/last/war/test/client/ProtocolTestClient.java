package com.gzc.just.play.last.war.test.client;

import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.common.handler.VirtualThreadServerFramework;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.test.handler.*;
import com.gzc.just.play.last.war.protobuf.gc.GCToCS;
import com.gzc.just.play.last.war.protobuf.gs.GSToGC;
import com.gzc.just.play.last.war.common.serializer.SerializerFactory;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;
import io.netty.handler.codec.LengthFieldPrepender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.nio.ByteOrder;

/**
 * Protocol test client to verify protocol compatibility with Unity client format.
 * This version integrates with the Virtual Thread Framework for unified message handling.
 */
public class ProtocolTestClient {
    private static final Logger logger = LoggerFactory.getLogger(ProtocolTestClient.class);
    
    private final String host;
    private final int port;
    private final boolean useVirtualThreadFramework;
    private EventLoopGroup group;
    private Channel channel;
    
    // Virtual thread framework components
    private VirtualThreadServerFramework framework;
    private long sessionId = -1;
    
    public ProtocolTestClient(String host, int port) {
        this(host, port, false);
    }
    
    public ProtocolTestClient(String host, int port, boolean useVirtualThreadFramework) {
        this.host = host;
        this.port = port;
        this.useVirtualThreadFramework = useVirtualThreadFramework;
    }
    
    public void connect() throws Exception {
        logger.info("Connecting to {}:{} with virtual thread framework: {}", host, port, useVirtualThreadFramework);
        
        group = new NioEventLoopGroup();
        
        // Initialize virtual thread framework if enabled
        if (useVirtualThreadFramework) {
            framework = new VirtualThreadServerFramework(VirtualThreadServerFramework.ServerType.TEST_CLIENT);
            initializeHandlers();
        }
        
        try {
            Bootstrap b = new Bootstrap();
            b.group(group)
             .channel(NioSocketChannel.class)
             .option(ChannelOption.TCP_NODELAY, true)
             .handler(new ChannelInitializer<SocketChannel>() {
                 @Override
                 protected void initChannel(SocketChannel ch) throws Exception {
                     // Add message encoder and decoder for Unity client compatibility
                     ch.pipeline().addLast("decoder", new LengthFieldBasedFrameDecoder(ByteOrder.LITTLE_ENDIAN,1024*1024, 0, 4, 0,4, true));
                     ch.pipeline().addLast("encoder", new LengthFieldPrepender(ByteOrder.LITTLE_ENDIAN, 4,0, false));

                     ch.pipeline().addLast(useVirtualThreadFramework ? 
                         new VirtualThreadClientHandler() : new ClientHandler());
                 }
             });
            
            channel = b.connect(host, port).sync().channel();
            logger.info("Connected to {}:{} with virtual thread framework: {}", host, port, useVirtualThreadFramework);
        } catch (Exception e) {
            logger.error("Failed to connect to {}:{}", host, port, e);
            throw e;
        }
    }
    
    /**
     * Initialize message handlers for the virtual thread framework
     */
    private void initializeHandlers() {
        framework.registerHandler(new TestAskRetHandler());
        framework.registerHandler(new TestLoginHandler());
        framework.registerHandler(new TestPingRetHandler());
        framework.registerHandler(new TestReconnectHandler());
        
        logger.info("Initialized {} handlers for ProtocolTestClient with virtual thread framework", 
                   framework.getHandlerManager().getHandlerCount());
    }
    
    public void sendLoginRequest(String username, String password, String deviceId) throws IOException {
        logger.info("Sending login request: username={}, deviceId={}", username, deviceId);
        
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
    }

    public void sendHeartbeat() throws IOException {
        logger.info("Sending heartbeat");

        // 注意：心跳请求消息应该由客户端发送，但在协议中没有明确定义
        // 这里暂时不发送心跳请求，只接收服务器的心跳响应
    }
    
    public void disconnect() throws Exception {
        logger.info("Disconnecting from {}:{} with virtual thread framework: {}", host, port, useVirtualThreadFramework);
        
        // Stop virtual thread session if active
        if (useVirtualThreadFramework && sessionId != -1 && framework != null) {
            framework.stopSession(sessionId);
        }
        
        if (channel != null) {
            channel.close().sync();
        }
        
        if (group != null) {
            group.shutdownGracefully();
        }
    }
    
    /**
     * 传统客户端处理器，不使用虚拟线程框架
     */
    private class ClientHandler extends SimpleChannelInboundHandler<io.netty.buffer.ByteBuf> {
        private final Logger logger = LoggerFactory.getLogger(ClientHandler.class);
        
        @Override
        public void channelActive(ChannelHandlerContext ctx) throws Exception {
            logger.info("Connected to server: {}", ctx.channel().remoteAddress());
        }
        
        @Override
        protected void channelRead0(ChannelHandlerContext ctx, io.netty.buffer.ByteBuf msg) throws Exception {
            int length = msg.readableBytes();
            //首先读取4个字节的长度位
            int messageId = msg.readIntLE();
            logger.info("Received message from server: messageId={}", messageId);

            //读取报文内容
            int bodyLen = length - 4;
            byte[] bytes = new byte[bodyLen];
            msg.readBytes(bytes, 0, bodyLen);
            
            Object message = null;
            try {
                message = SerializerFactory.getSerializer().deserializeFromBytes(bytes, messageId);
            } catch (Exception e) {
                logger.error("Failed to deserialize message", e);
                return;
            }
            
            logger.info("Received message from server: messageId={}, bodyLength={}",
                    messageId, bytes.length);
            
            // Try to deserialize response
            if (messageId == 5) { // eMsgToGCFromGS_GCAskRet
                if (message instanceof GSToGC.AskRet response) {
                    logger.info("Received message from server: messageId={}, bodyLength={}, msg={}",
                            messageId, bytes.length, response.toString());
                    handleLoginResponse(response);
                } else {
                    logger.error("Expected AskRet but got: {}", message != null ? message.getClass().getName() : "null");
                }
            } else if (messageId == 1) { // eMsgToGCFromGS_GCAskPingRet
                if (message instanceof GSToGC.PingRet) {
                    handlePingResponse((GSToGC.PingRet) message);
                } else {
                    logger.error("Expected PingRet but got: {}", message != null ? message.getClass().getName() : "null");
                }
            } else {
                logger.warn("Unknown message type: {}", messageId);
            }
        }
        
        private void handleLoginResponse(GSToGC.AskRet loginResponse) {
            try {
                logger.info("Login response: {}", loginResponse);
                if (loginResponse.getErrorcode() == 0) {
                    logger.info("Login successful!");
                } else {
                    logger.info("Login failed with error code: {}", loginResponse.getErrorcode());
                }
            } catch (Exception e) {
                logger.error("Error handling login response", e);
            }
        }
        
        private void handlePingResponse(GSToGC.PingRet pingResponse) {
            try {
                logger.info("Ping response: {}", pingResponse);
            } catch (Exception e) {
                logger.error("Error handling ping response", e);
            }
        }
        
        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
            logger.error("Client exception", cause);
            ctx.close();
        }
        
        @Override
        public void channelInactive(ChannelHandlerContext ctx) throws Exception {
            logger.info("Disconnected from server: {}", ctx.channel().remoteAddress());
        }
    }
    
    /**
     * 使用虚拟线程框架的客户端处理器
     */
    private class VirtualThreadClientHandler extends SimpleChannelInboundHandler<io.netty.buffer.ByteBuf> {
        private final Logger logger = LoggerFactory.getLogger(VirtualThreadClientHandler.class);
        
        @Override
        public void channelActive(ChannelHandlerContext ctx) throws Exception {
            logger.info("Connected to server: {} with virtual thread framework", ctx.channel().remoteAddress());
            
            // Start a virtual thread session for this connection
            sessionId = framework.startSession(ctx);
        }
        
        @Override
        protected void channelRead0(ChannelHandlerContext ctx, io.netty.buffer.ByteBuf msg) throws Exception {
            int length = msg.readableBytes();
            //首先读取4个字节的长度位
            int messageId = msg.readIntLE();
            logger.info("Received message from server: messageId={}", messageId);

            //读取报文内容
            int bodyLen = length - 4;
            byte[] bytes = new byte[bodyLen];
            msg.readBytes(bytes, 0, bodyLen);
            
            // Submit message to virtual thread framework for processing
            if (sessionId != -1) {
                framework.submitMessage(sessionId, messageId, bytes);
            } else {
                logger.error("No active session to submit message: messageId={}", messageId);
            }
        }
        
        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
            logger.error("Client exception with virtual thread framework", cause);
            ctx.close();
        }
        
        @Override
        public void channelInactive(ChannelHandlerContext ctx) throws Exception {
            logger.info("Disconnected from server: {} with virtual thread framework", ctx.channel().remoteAddress());
            
            // Stop the virtual thread session
            if (sessionId != -1 && framework != null) {
                framework.stopSession(sessionId);
                sessionId = -1;
            }
        }
    }
    
    public static void main(String[] args) throws Exception {
        String host = "127.0.0.1";
        int port = 40001;
        boolean useVirtualThreadFramework = false;
        
        // Parse command line arguments
        for (int i = 0; i < args.length; i++) {
            if ("--host".equals(args[i]) && i + 1 < args.length) {
                host = args[++i];
            } else if ("--port".equals(args[i]) && i + 1 < args.length) {
                port = Integer.parseInt(args[++i]);
            } else if ("--virtual".equals(args[i])) {
                useVirtualThreadFramework = true;
            } else if ("--help".equals(args[i])) {
                System.out.println("Usage: ProtocolTestClient [--host HOST] [--port PORT] [--virtual]");
                System.out.println("  --host    Server host (default: 127.0.0.1)");
                System.out.println("  --port    Server port (default: 40001)");
                System.out.println("  --virtual Use virtual thread framework");
                return;
            }
        }
        
        logger.info("Starting ProtocolTestClient with host={}, port={}, virtualThreadFramework={}", 
                   host, port, useVirtualThreadFramework);
        
        ProtocolTestClient client = new ProtocolTestClient(host, port, useVirtualThreadFramework);
        
        try {
            // Connect to server
            client.connect();
            
            // Send login request
            client.sendLoginRequest("testuser", "testpass", "device123");

            for (int i = 0; i < 10; i++) {
                // Send a single heartbeat
                client.sendHeartbeat();
                Thread.sleep(5000);
            }

            // Wait for response
//            Thread.sleep(5000);
        } finally {
            // Disconnect
            client.disconnect();
        }
    }
}