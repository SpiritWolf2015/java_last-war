package com.gzc.just.play.last.war.gateserver.handler;

import com.gzc.just.play.last.war.common.message.Message;
import com.gzc.just.play.last.war.common.message.MessageConstants;
import com.gzc.just.play.last.war.common.protobuf.LoginRequest;
import com.gzc.just.play.last.war.common.protobuf.LoginResponse;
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
    public LoginResponse handleLogin(ChannelHandlerContext ctx, Object message) {
        LoginRequest loginRequest = (LoginRequest)message;
        logger.info("Handling login request from: {}", ctx.channel().remoteAddress());

        try {
            logger.info("Login request: username={}, deviceId={}", loginRequest.getUsername(), loginRequest.getDeviceId());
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
            return null;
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
    private LoginResponse createLoginResponse(int result, String message, long userId, String sessionId) {
        LoginResponse response = new LoginResponse();
        response.setResult(result);
        response.setMessage(message);
        response.setUserId(userId);
        response.setSessionId(sessionId);
        return response;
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