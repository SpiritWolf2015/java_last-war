package com.gzc.just.play.last.war.loginserver.handler;

import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.serializer.ProtobufDeserializer;
import com.gzc.just.play.last.war.common.serializer.MessageDeserializer;
import com.gzc.just.play.last.war.loginserver.service.AuthService;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 登录消息处理器
 * 处理用户登录请求
 */
@Component
public class LoginMessageHandler implements SimpleMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(LoginMessageHandler.class);
    
    @Autowired
    private AuthService authService;
    
    private static final int LOGIN = 4001;
    
    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        // 从消息中解析用户名和密码
        String username = extractUsername(message);
        String password = extractPassword(message);
        
        // 验证输入
        if (username == null || username.trim().isEmpty() || 
            password == null || password.trim().isEmpty()) {
            sendLoginResponse(ctx, null, false, "Username and password are required");
            return;
        }
        
        // 进行登录验证
        Map<String, Object> loginResult = authService.authenticate(username, password);
        
        // 检查登录结果
        boolean success = (Boolean) loginResult.getOrDefault("success", false);
        String messageStr = (String) loginResult.getOrDefault("message", "Login failed");
        
        // 发送登录响应
        if (success) {
            // 登录成功，保存用户ID到通道上下文
            Long userId = (Long) loginResult.get("userId");
            io.netty.util.AttributeKey<Long> userIdKey = io.netty.util.AttributeKey.valueOf("userId");
            ctx.channel().attr(userIdKey).set(userId);
            
            logger.info("User {} (ID: {}) logged in successfully", username, userId);
        } else {
            logger.warn("Login failed for user: {}", username);
        }
        
        sendLoginResponse(ctx, loginResult, success, messageStr);
    }
    
    private String extractUsername(Object message) {
        // 实际实现中应该从消息对象中解析用户名
        // 这里返回示例值
        return "testuser";
    }
    
    private String extractPassword(Object message) {
        // 实际实现中应该从消息对象中解析密码
        // 这里返回示例值
        return "testpass";
    }
    
    private void sendLoginResponse(ChannelHandlerContext ctx, Map<String, Object> loginResult, 
                                  boolean success, String message) {
        // 实际实现中应该构造并发送登录响应消息
        logger.info("Sending login response: success={}, message={}", success, message);
        
        // 示例：打印登录结果内容（实际实现中应该将结果序列化为响应消息）
        if (success && loginResult != null) {
            logger.debug("Login result content:");
            for (Map.Entry<String, Object> entry : loginResult.entrySet()) {
                if (!"password".equals(entry.getKey())) { // 不打印密码
                    logger.debug("{}: {}", entry.getKey(), entry.getValue());
                }
            }
        }
    }

    @Override
    public int getMessageId() {
        return LOGIN;
    }
    
    @Override
    public String getName() {
        return "LoginMessageHandler";
    }
    
    @Override
    public MessageDeserializer getDeserializer() {
        // 返回反序列化器
        return new ProtobufDeserializer<>(Object.class, LOGIN, bytes -> {
            // 实际实现中应该根据具体的消息类型进行反序列化
            // 这里只是示例，返回null
            return null;
        });
    }
    
    @Override
    public Logger getLogger() {
        return logger;
    }
}