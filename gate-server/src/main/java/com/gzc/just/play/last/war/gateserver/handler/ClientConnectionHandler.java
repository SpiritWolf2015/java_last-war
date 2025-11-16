package com.gzc.just.play.last.war.gateserver.handler;

import com.gzc.just.play.last.war.common.message.Message;
import com.gzc.just.play.last.war.common.message.MessageConstants;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.common.protobuf.LoginResponse;
import com.gzc.just.play.last.war.common.protobuf.PingRequest;
import com.gzc.just.play.last.war.common.protobuf.PingResponse;
import com.gzc.just.play.last.war.common.serializer.JavaSerializer;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Handler for client connections.
 * Processes messages from Unity client and routes them to appropriate handlers.
 */
public class ClientConnectionHandler extends SimpleChannelInboundHandler<ByteBuf> {
    private static final Logger logger = LoggerFactory.getLogger(ClientConnectionHandler.class);
    
    private final LoginHandler loginHandler;
    private final ConcurrentHashMap<Long, ChannelHandlerContext> authenticatedClients;
    private final AtomicLong sessionIdGenerator;
    
    public ClientConnectionHandler() {
        this.loginHandler = new LoginHandler();
        this.authenticatedClients = new ConcurrentHashMap<>();
        this.sessionIdGenerator = new AtomicLong(1000);
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, ByteBuf msg) throws Exception {
        int length = msg.readableBytes();
        //首先读取4个字节的长度位
        int messageId = msg.readIntLE();
        logger.info("Received message from client: messageId={}", messageId);

        //读取报文内容
        int bodyLen = length - 4;
        byte[] bytes = new byte[bodyLen];
        msg.readBytes(bytes, 0, bodyLen);
        Object message = JavaSerializer.byteArrayToObject(bytes);

        switch (messageId) {
            case MessageConstants.CG_USER_LOGIN:
                handleLogin(ctx, message);
                break;
            case MessageConstants.CG_HEARTBEAT:
                handleHeartbeat(ctx, (PingRequest) message);
                break;
//            case MessageConstants.CG_QUICK_BATTLE:
//                handleQuickBattle(ctx, message);
//                break;
            default:
                logger.warn("Unknown message type: {}", messageId);
                break;
        }
    }

    @Override
    public void channelActive(ChannelHandlerContext ctx) throws Exception {
        logger.info("Client connected: {}", ctx.channel().remoteAddress());
        
        // Generate a session ID for this client
        long sessionId = sessionIdGenerator.incrementAndGet();
        ctx.channel().attr(ClientAttributes.SESSION_ID).set(sessionId);
        
        logger.info("Generated session ID: {} for client: {}", sessionId, ctx.channel().remoteAddress());
        
        super.channelActive(ctx);
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
        logger.error("Client connection exception", cause);
        ctx.close();
    }
    
    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        logger.info("Client disconnected: {}", ctx.channel().remoteAddress());
        
        // Remove from authenticated clients
        Long sessionId = ctx.channel().attr(ClientAttributes.SESSION_ID).get();
        if (sessionId != null) {
            authenticatedClients.remove(sessionId);
        }
        
        super.channelInactive(ctx);
    }
    
    /**
     * Handle login message.
     */
    private void handleLogin(ChannelHandlerContext ctx, Object message) {
        try {
            LoginResponse response = loginHandler.handleLogin(ctx, message);
            if (null == response) {
                return;
            }

            NetUtils.javaSerializeAndSendMsg(ctx.channel(), MessageConstants.GS_LOGIN_RESP, response);

            if (response.getResult() == 0) {
                // Check if login was successful (result == 0)
                // This is simplified - in a real implementation, we would check the response content
                Long sessionId = ctx.channel().attr(ClientAttributes.SESSION_ID).get();
                if (sessionId != null) {
                    authenticatedClients.put(sessionId, ctx);
                }
            }
        } catch (Exception e) {
            logger.error("Error handling login", e);
        }
    }
    
    /**
     * Handle heartbeat/ping message.
     */
    private void handleHeartbeat(ChannelHandlerContext ctx, PingRequest message) throws IOException {
        logger.info("Received heartbeat from client");
        
        // Create ping response
        PingResponse response = createPingResponse(message);
        NetUtils.javaSerializeAndSendMsg(ctx.channel(), MessageConstants.GS_PING_RESP, response);
    }
    
    /**
     * Handle quick battle request.
     */
    private void handleQuickBattle(ChannelHandlerContext ctx, Message message) {
        logger.debug("Received quick battle request");
        
        // For now, just acknowledge the request
        Message response = createBattleResponse(message);
        ctx.channel().writeAndFlush(response);
    }
    
    /**
     * Create a ping response.
     */
    private PingResponse createPingResponse(PingRequest request) {
        return new PingResponse(System.currentTimeMillis());
    }
    
    /**
     * Create a battle response.
     */
    private Message createBattleResponse(Message request) {
        // Simple battle response
        String responseText = "Battle request received";
        return new Message(MessageConstants.GS_LOGIN_RESP, responseText.getBytes());
    }
    
    /**
     * Client connection attributes.
     */
    public static class ClientAttributes {
        public static final io.netty.util.AttributeKey<Long> SESSION_ID = 
            io.netty.util.AttributeKey.valueOf("sessionId");
        public static final io.netty.util.AttributeKey<Long> USER_ID = 
            io.netty.util.AttributeKey.valueOf("userId");
        public static final io.netty.util.AttributeKey<String> USERNAME = 
            io.netty.util.AttributeKey.valueOf("username");
    }
}