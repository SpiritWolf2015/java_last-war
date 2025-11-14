package com.gzc.just.play.last.war.test.client;

import com.gzc.just.play.last.war.common.message.Message;
import com.gzc.just.play.last.war.common.message.MessageConstants;
import com.gzc.just.play.last.war.common.protobuf.ProtobufMessages;
import com.gzc.just.play.last.war.common.serializer.ProtobufMessageSerializer;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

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
                     ch.pipeline()
                      .addLast(new ClientHandler());
                 }
             });
            
            channel = b.connect(host, port).sync().channel();
            logger.info("Connected to {}:{}", host, port);
        } catch (Exception e) {
            logger.error("Failed to connect to {}:{}", host, port, e);
            throw e;
        }
    }
    
    public void sendLoginRequest(String username, String password, String deviceId) {
        logger.info("Sending login request: username={}, deviceId={}", username, deviceId);
        
        // Create login request compatible with C++ server format
        ProtobufMessages.LoginRequest loginRequest = new ProtobufMessages.LoginRequest();
        loginRequest.setName(username);
        loginRequest.setPasswd(password);
        loginRequest.setEquimentid(deviceId);
        
        // For now, send a simple text message to test connection
        String loginText = String.format("name:%s,password:%s,device:%s", username, password, deviceId);
        byte[] loginData = loginText.getBytes(StandardCharsets.UTF_8);
        
        // Create message in Unity client format: [4-byte message ID][message body]
        io.netty.buffer.ByteBuf buffer = io.netty.buffer.Unpooled.buffer();
        buffer.order(ByteOrder.BIG_ENDIAN);
        // Directly use the message ID from C++ server
        int loginMsgId = 8193; // GCToCS::eMsgToGSToCSFromGC_AskLogin
        buffer.writeInt(loginMsgId);
        buffer.writeBytes(loginData);
        
        // Debug output
        byte[] msgIdBytes = new byte[4];
        msgIdBytes[0] = (byte)(loginMsgId >> 24);
        msgIdBytes[1] = (byte)(loginMsgId >> 16);
        msgIdBytes[2] = (byte)(loginMsgId >> 8);
        msgIdBytes[3] = (byte)(loginMsgId);
        System.out.println("Login message ID bytes: " + 
            (msgIdBytes[0] & 0xFF) + ", " + 
            (msgIdBytes[1] & 0xFF) + ", " + 
            (msgIdBytes[2] & 0xFF) + ", " + 
            (msgIdBytes[3] & 0xFF));
        
        logger.info("Sending message ID: {} (0x{}) bytes: {}, {}, {}, {}", 
                   loginMsgId, 
                   Integer.toHexString(loginMsgId),
                   (loginMsgId >> 24) & 0xFF,
                   (loginMsgId >> 16) & 0xFF,
                   (loginMsgId >> 8) & 0xFF,
                   loginMsgId & 0xFF);
        
        // Send the message
        channel.writeAndFlush(buffer);
    }
    
    public void sendHeartbeat() {
        logger.debug("Sending heartbeat");
        
        // For now, send a simple timestamp
        String pingText = String.valueOf(System.currentTimeMillis());
        byte[] pingData = pingText.getBytes(StandardCharsets.UTF_8);
        
        // Create message in Unity client format
        io.netty.buffer.ByteBuf buffer = io.netty.buffer.Unpooled.buffer();
        buffer.order(ByteOrder.BIG_ENDIAN);
        buffer.writeInt(MessageConstants.CG_HEARTBEAT);
        buffer.writeBytes(pingData);
        
        // Send the message
        channel.writeAndFlush(buffer);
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
            // Read message ID
            if (msg.readableBytes() < 4) {
                return; // Not enough data
            }
            
            msg.markReaderIndex();
            int messageId = msg.order(ByteOrder.BIG_ENDIAN).readInt();
            
            // Read message body
            byte[] bodyBytes = new byte[msg.readableBytes()];
            msg.readBytes(bodyBytes);
            
            logger.info("Received message from server: messageId={}, bodyLength={}", messageId, bodyBytes.length);
            
            // Try to deserialize response
            if (messageId == MessageConstants.GS_LOGIN_RESP) {
                handleLoginResponse(bodyBytes);
            } else if (messageId == MessageConstants.GS_PING_RESP) {
                handlePingResponse(bodyBytes);
            } else {
                logger.warn("Unknown message type: {}", messageId);
            }
        }
        
        private void handleLoginResponse(byte[] data) {
            try {
                String response = new String(data, StandardCharsets.UTF_8);
                logger.info("Login response: {}", response);
            } catch (Exception e) {
                logger.error("Error handling login response", e);
            }
        }
        
        private void handlePingResponse(byte[] data) {
            try {
                String response = new String(data, StandardCharsets.UTF_8);
                logger.debug("Ping response: {}", response);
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
            
            // Wait a bit for response
            Thread.sleep(3000);
            
            // Send a single heartbeat
            client.sendHeartbeat();
            
            // Wait for response
            Thread.sleep(3000);
        } finally {
            // Disconnect
            client.disconnect();
        }
    }
}