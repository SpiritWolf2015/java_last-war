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
        logger.info("Handling login request from: {}", ctx.channel().remoteAddress());
        
        try {
            // Deserialize login request
            ProtobufMessages.LoginRequest loginRequest = (ProtobufMessages.LoginRequest) 
                protobufSerializer.deserializeFromBytes(message.getBody(), message.getMessageId());
            
            if (loginRequest == null) {
                logger.error("Failed to deserialize login request");
                return createErrorResponse("Invalid message format");
            }
            
            logger.debug("Login request: username={}, deviceId={}", 
                        loginRequest.getUsername(), loginRequest.getDeviceId());
            
            // For now, just accept any login (will be replaced with actual authentication)
            boolean loginSuccess = true; // Simple validation
            
            if (loginSuccess) {
                logger.info("Login successful for user: {}", loginRequest.getUsername());
                return createLoginResponse(0, "Login successful", 12345L, "session-token-12345");
            } else {
                logger.warn("Login failed for user: {}", loginRequest.getUsername());
                return createLoginResponse(1, "Login failed", 0L, "");
            }
            
        } catch (Exception e) {
            logger.error("Error processing login request", e);
            return createErrorResponse("Server error during login");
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
        ProtobufMessages.LoginResponse response = new ProtobufMessages.LoginResponse(result, message);
        response.setUserId(userId);
        response.setSessionId(sessionId);
        
        byte[] responseBytes = protobufSerializer.serializeToBytes(response);
        
        return new Message(MessageConstants.GS_LOGIN_RESP, responseBytes);
    }
    
    /**
     * Create an error response message.
     * 
     * @param errorMessage Error message
     * @return Response message
     */
    private Message createErrorResponse(String errorMessage) {
        ProtobufMessages.LoginResponse response = new ProtobufMessages.LoginResponse(1, errorMessage);
        
        byte[] responseBytes = protobufSerializer.serializeToBytes(response);
        
        return new Message(MessageConstants.GS_LOGIN_RESP, responseBytes);
    }
}