package com.gzc.just.play.last.war.test.client;

import com.gzc.just.play.last.war.common.message.MessageConstants;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.gc.GCToCS;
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
 * Simple test client to verify protocol compatibility with Unity client format.
 */
public class ProtocolTestClient {
    private static final Logger logger = LoggerFactory.getLogger(ProtocolTestClient.class);
    
    private final String host;
    private final int port;
    private EventLoopGroup group;
    private Channel channel;
    
    public ProtocolTestClient(String host, int port) {
        this.host = host;
        this.port = port;
    }
    
    public void connect() throws Exception {
        logger.info("Connecting to {}:{}", host, port);
        
        group = new NioEventLoopGroup();
        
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

                     ch.pipeline().addLast(new ClientHandler());
                 }
             });
            
            channel = b.connect(host, port).sync().channel();
            logger.info("Connected to {}:{}", host, port);
        } catch (Exception e) {
            logger.error("Failed to connect to {}:{}", host, port, e);
            throw e;
        }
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

        NetUtils.sendMsg(channel, MessageConstants.CG_USER_LOGIN, loginRequest);
    }

    public void sendHeartbeat() throws IOException {
        logger.info("Sending heartbeat");

        GCToCS.PingRequest pingRequest = GCToCS.PingRequest.newBuilder()
                .setTimestamp(System.currentTimeMillis())
                .build();
        NetUtils.sendMsg(channel, MessageConstants.CG_HEARTBEAT, pingRequest);
    }
    
    public void disconnect() throws Exception {
        if (channel != null) {
            channel.close().sync();
        }
        
        if (group != null) {
            group.shutdownGracefully();
        }
    }
    
    private static class ClientHandler extends SimpleChannelInboundHandler<io.netty.buffer.ByteBuf> {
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
            if (messageId == MessageConstants.GS_LOGIN_RESP) {
                if (message instanceof GCToCS.LoginResponse response) {
                    logger.info("Received message from server: messageId={}, bodyLength={}, msg={}",
                            messageId, bytes.length, response.toString());
                    handleLoginResponse(response);
                } else {
                    logger.error("Expected LoginResponse but got: {}", message != null ? message.getClass().getName() : "null");
                }
            } else if (messageId == MessageConstants.GS_PING_RESP) {
                if (message instanceof GCToCS.PingResponse) {
                    handlePingResponse((GCToCS.PingResponse) message);
                } else {
                    logger.error("Expected PingResponse but got: {}", message != null ? message.getClass().getName() : "null");
                }
            } else {
                logger.warn("Unknown message type: {}", messageId);
            }
        }
        
        private void handleLoginResponse(GCToCS.LoginResponse loginResponse) {
            try {
                logger.info("Login response: {}", loginResponse);
            } catch (Exception e) {
                logger.error("Error handling login response", e);
            }
        }
        
        private void handlePingResponse(GCToCS.PingResponse pingResponse) {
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
    
    public static void main(String[] args) throws Exception {
        String host = "127.0.0.1";
        int port = 40001;
        
        ProtocolTestClient client = new ProtocolTestClient(host, port);
        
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