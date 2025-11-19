package com.gzc.just.play.last.war.centralserver.handler;

import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.serializer.ProtobufDeserializer;
import com.gzc.just.play.last.war.common.serializer.MessageDeserializer;
import com.gzc.just.play.last.war.centralserver.service.UserService;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 用户消息处理器
 * 处理用户相关的消息，如获取用户信息、更新用户状态等
 */
@Component
public class UserMessageHandler implements SimpleMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(UserMessageHandler.class);
    
    @Autowired
    private UserService userService;
    
    private static final int USER_MESSAGE = 3002;
    
    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        // 从上下文中获取玩家ID
        io.netty.util.AttributeKey<Long> playerIdKey = io.netty.util.AttributeKey.valueOf("playerId");
        Long playerId = ctx.channel().attr(playerIdKey).get();
        if (playerId == null) {
            logger.error("Player ID not found in context, cannot process user message");
            return;
        }
        
        // 从消息中解析操作类型
        String operation = extractOperation(message);
        
        switch (operation) {
            case "getUserInfo":
                handleGetUserInfo(playerId, ctx);
                break;
            case "updateUserStatus":
                handleUpdateUserStatus(playerId, message, ctx);
                break;
            case "getOnlineFriends":
                handleGetOnlineFriends(playerId, ctx);
                break;
            default:
                logger.warn("Unknown user operation: {}", operation);
                break;
        }
    }
    
    /**
     * 处理获取用户信息请求
     */
    private void handleGetUserInfo(Long playerId, ChannelHandlerContext ctx) {
        // 获取用户信息
        Map<String, Object> userInfo = userService.getUserInfo(playerId);
        
        // 发送用户信息响应
        if (userInfo != null) {
            sendUserInfoResponse(ctx, userInfo, true, "User info retrieved successfully");
            logger.info("Retrieved info for user: {}", playerId);
        } else {
            sendUserInfoResponse(ctx, null, false, "User not found: " + playerId);
            logger.warn("User not found: {}", playerId);
        }
    }
    
    /**
     * 处理更新用户状态请求
     */
    private void handleUpdateUserStatus(Long playerId, Object message, ChannelHandlerContext ctx) {
        // 从消息中解析状态信息
        Map<String, Object> statusInfo = extractStatusInfo(message);
        
        // 更新用户状态
        if (userService.updateUserStatus(playerId, statusInfo)) {
            sendUpdateStatusResponse(ctx, true, "User status updated successfully");
            logger.info("Updated status for user: {}", playerId);
        } else {
            sendUpdateStatusResponse(ctx, false, "Failed to update user status");
            logger.warn("Failed to update status for user: {}", playerId);
        }
    }
    
    /**
     * 处理获取在线好友请求
     */
    private void handleGetOnlineFriends(Long playerId, ChannelHandlerContext ctx) {
        // 获取在线好友列表
        Map<Long, Map<String, Object>> onlineFriends = userService.getOnlineFriends(playerId);
        
        // 发送在线好友列表响应
        sendOnlineFriendsResponse(ctx, onlineFriends, true, "Online friends retrieved successfully");
        logger.info("Retrieved {} online friends for user: {}", onlineFriends.size(), playerId);
    }
    
    private String extractOperation(Object message) {
        // 实际实现中应该从消息对象中解析操作类型
        // 这里返回示例值
        return "getUserInfo";
    }
    
    private Map<String, Object> extractStatusInfo(Object message) {
        // 实际实现中应该从消息对象中解析状态信息
        // 这里返回示例值
        return Map.of(
            "status", "online",
            "location", "lobby",
            "gameMode", "normal"
        );
    }
    
    private void sendUserInfoResponse(ChannelHandlerContext ctx, Map<String, Object> userInfo, 
                                     boolean success, String message) {
        // 实际实现中应该构造并发送用户信息响应消息
        logger.info("Sending user info response: success={}, message={}", success, message);
        
        // 示例：打印用户信息内容（实际实现中应该将信息序列化为响应消息）
        if (success && userInfo != null) {
            logger.debug("User info content:");
            for (Map.Entry<String, Object> entry : userInfo.entrySet()) {
                logger.debug("{}: {}", entry.getKey(), entry.getValue());
            }
        }
    }
    
    private void sendUpdateStatusResponse(ChannelHandlerContext ctx, boolean success, String message) {
        // 实际实现中应该构造并发送更新状态响应消息
        logger.info("Sending update status response: success={}, message={}", success, message);
    }
    
    private void sendOnlineFriendsResponse(ChannelHandlerContext ctx, Map<Long, Map<String, Object>> onlineFriends, 
                                         boolean success, String message) {
        // 实际实现中应该构造并发送在线好友响应消息
        logger.info("Sending online friends response: success={}, message={}, friendCount={}", 
                   success, message, onlineFriends.size());
        
        // 示例：打印在线好友内容（实际实现中应该将列表序列化为响应消息）
        if (success && !onlineFriends.isEmpty()) {
            logger.debug("Online friends content:");
            for (Map.Entry<Long, Map<String, Object>> entry : onlineFriends.entrySet()) {
                logger.debug("Friend ID: {}, Info: {}", entry.getKey(), entry.getValue());
            }
        }
    }

    @Override
    public int getMessageId() {
        return USER_MESSAGE;
    }
    
    @Override
    public String getName() {
        return "UserMessageHandler";
    }
    
    @Override
    public MessageDeserializer getDeserializer() {
        // 返回反序列化器
        return new ProtobufDeserializer<>(Object.class, USER_MESSAGE, bytes -> {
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