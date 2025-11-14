package com.gzc.just.play.last.war.gateserver.handler;

import com.gzc.just.play.last.war.common.message.Message;
import com.gzc.just.play.last.war.common.message.MessageConstants;
import com.gzc.just.play.last.war.common.protobuf.ProtobufMessages;
import com.gzc.just.play.last.war.common.serializer.ProtobufMessageSerializer;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Handler for login messages from Unity client.
 */
public class LoginHandler {
    private static final Logger logger = LoggerFactory.getLogger(LoginHandler.class);
    
    private final ProtobufMessageSerializer protobufSerializer;
    
    public LoginHandler() {
        this.protobufSerializer = new ProtobufMessageSerializer();
    }
    
    /**
     * Handle login request from client.
     * 
     * @param ctx Channel context
     * @param message Login message
     * @return Response message
     */
    public Message handleLogin(ChannelHandlerContext ctx, Message message) {
        logger.info("Handling login request from: {}, messageId: {}", 
                   ctx.channel().remoteAddress(), message.getMessageId());
        
        try {
            // For debugging, let's see what we received
            String bodyStr = new String(message.getBody());
            logger.info("Received message body: {}", bodyStr);
            
            // Parse text-based login request
            String username = "unknown";
            String password = "unknown";
            String deviceId = "unknown";
            
            if (bodyStr.startsWith("name:")) {
                // Simple format: name:username,password:password,device:deviceId
                String[] parts = bodyStr.split(",");
                for (String part : parts) {
                    if (part.startsWith("name:")) {
                        username = part.substring(5);
                    } else if (part.startsWith("password:")) {
                        password = part.substring(9);
                    } else if (part.startsWith("device:")) {
                        deviceId = part.substring(7);
                    }
                }
            }
            
            logger.info("Login request: username={}, deviceId={}", username, deviceId);
            
            // For now, just accept any login (will be replaced with actual authentication)
            boolean loginSuccess = true; // Simple validation
            
            if (loginSuccess) {
                logger.info("Login successful for user: {}", username);
                return createLoginResponse(0, "Login successful", 12345L, "session-token-12345");
            } else {
                logger.warn("Login failed for user: {}", username);
                return createLoginResponse(1, "Login failed", 0L, "");
            }
            
        } catch (Exception e) {
            logger.error("Error processing login request", e);
            return createErrorResponse("Server error during login: " + e.getMessage());
        }
    }
    
    /**
     * Create a login response message.
     * 
     * @param result 0 for success, non-zero for error
     * @param message Response message
     * @param userId User ID (if successful)
     * @param sessionId Session ID (if successful)
     * @return Response message
     */
    private Message createLoginResponse(int result, String message, long userId, String sessionId) {
        // For simplicity, send text response instead of protobuf for now
        String responseText = String.format("result:%d,message:%s,userId:%d,sessionId:%s", 
                                           result, message, userId, sessionId);
        byte[] responseBytes = responseText.getBytes();
        
        return new Message(MessageConstants.GS_LOGIN_RESP, responseBytes);
    }
    
    /**
     * Create an error response message.
     * 
     * @param errorMessage Error message
     * @return Response message
     */
    private Message createErrorResponse(String errorMessage) {
        // For simplicity, send text response instead of protobuf for now
        String responseText = String.format("result:1,message:%s,userId:0,sessionId:", errorMessage);
        byte[] responseBytes = responseText.getBytes();
        
        return new Message(MessageConstants.GS_LOGIN_RESP, responseBytes);
    }
}