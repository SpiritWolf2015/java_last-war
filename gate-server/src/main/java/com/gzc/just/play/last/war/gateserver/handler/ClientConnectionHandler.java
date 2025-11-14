package com.gzc.just.play.last.war.gateserver.handler;

import com.gzc.just.play.last.war.common.message.Message;
import com.gzc.just.play.last.war.common.message.MessageConstants;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Handler for client connections.
 * Processes messages from Unity client and routes them to appropriate handlers.
 */
public class ClientConnectionHandler extends SimpleChannelInboundHandler<Message> {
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
    public void channelActive(ChannelHandlerContext ctx) throws Exception {
        logger.info("Client connected: {}", ctx.channel().remoteAddress());
        
        // Generate a session ID for this client
        long sessionId = sessionIdGenerator.incrementAndGet();
        ctx.channel().attr(ClientAttributes.SESSION_ID).set(sessionId);
        
        logger.info("Generated session ID: {} for client: {}", sessionId, ctx.channel().remoteAddress());
        
        super.channelActive(ctx);
    }
    
    @Override
    protected void channelRead0(ChannelHandlerContext ctx, Message message) throws Exception {
        int messageId = message.getMessageId();
        logger.debug("Received message from client: messageId={}", messageId);
        
        switch (messageId) {
            case MessageConstants.CG_USER_LOGIN:
                handleLogin(ctx, message);
                break;
                
            case MessageConstants.CG_HEARTBEAT:
                handleHeartbeat(ctx, message);
                break;
                
            case MessageConstants.CG_QUICK_BATTLE:
                handleQuickBattle(ctx, message);
                break;
                
            default:
                logger.warn("Unknown message type: {}", messageId);
                break;
        }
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
    private void handleLogin(ChannelHandlerContext ctx, Message message) {
        try {
            Message response = loginHandler.handleLogin(ctx, message);
            ctx.channel().writeAndFlush(response);
            
            // If login successful, add to authenticated clients
            if (response.getMessageId() == MessageConstants.GS_LOGIN_RESP) {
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
    private void handleHeartbeat(ChannelHandlerContext ctx, Message message) {
        logger.debug("Received heartbeat from client");
        
        // Create ping response
        Message response = createPingResponse(message);
        ctx.channel().writeAndFlush(response);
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
    private Message createPingResponse(Message request) {
        // Simple ping response with current timestamp
        byte[] timestampBytes = String.valueOf(System.currentTimeMillis()).getBytes();
        return new Message(MessageConstants.GS_PING_RESP, timestampBytes);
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