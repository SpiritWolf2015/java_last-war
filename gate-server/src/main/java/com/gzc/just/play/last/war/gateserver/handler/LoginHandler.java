package com.gzc.just.play.last.war.gateserver.handler;

import com.gzc.just.play.last.war.common.message.MessageConstants;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.common.protobuf.LoginRequest;
import com.gzc.just.play.last.war.common.protobuf.LoginResponse;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Handler for login messages from Unity client.
 */
public class LoginHandler {
    private static final Logger logger = LoggerFactory.getLogger(LoginHandler.class);
    
    /**
     * 处理客户端登录请求。
     * 
     * @param ctx 通道上下文
     * @param message 登录消息
     * @return 响应消息
     */
    public LoginResponse handleLogin(ChannelHandlerContext ctx, Object message) {
        LoginRequest loginRequest = (LoginRequest)message;
        logger.info("Handling login request from: {}", ctx.channel().remoteAddress());

        try {
            logger.info("Login request: username={}, deviceId={}", loginRequest.getUsername(), loginRequest.getDeviceId());
            // 简单验证：目前接受所有登录请求（后续会被实际身份验证替换）
            boolean loginSuccess = true; // 简单验证
            
            if (loginSuccess) {
                logger.info("Login successful for user: {}", loginRequest.getUsername());
                LoginResponse response = createLoginResponse(0, "Login successful", 12345L, "session-token-12345");
                
                // 返回响应消息，由调用者负责发送
                return response;
            } else {
                logger.warn("Login failed for user: {}", loginRequest.getUsername());
                LoginResponse response = createLoginResponse(1, "Login failed", 0L, "");
                
                // 返回响应消息，由调用者负责发送
                return response;
            }
            
        } catch (Exception e) {
            logger.error("处理登录请求错误", e);
            return createLoginResponse(1, "Login error: " + e.getMessage(), 0L, "");
        }
    }
    
    /**
     * 创建登录响应消息。
     * 
     * @param result 0表示成功，非0表示错误
     * @param message 响应消息
     * @param userId 用户ID（成功时）
     * @param sessionId 会话ID（成功时）
     * @return 响应消息对象
     */
    private LoginResponse createLoginResponse(int result, String message, long userId, String sessionId) {
        LoginResponse response = new LoginResponse();
        response.setResult(result);
        response.setMessage(message);
        response.setUserId(userId);
        response.setSessionId(sessionId);
        response.setServerTime(System.currentTimeMillis());
        return response;
    }
}