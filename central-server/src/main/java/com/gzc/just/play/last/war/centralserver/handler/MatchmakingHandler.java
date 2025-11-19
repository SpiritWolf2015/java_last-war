package com.gzc.just.play.last.war.centralserver.handler;

import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.serializer.ProtobufDeserializer;
import com.gzc.just.play.last.war.common.serializer.MessageDeserializer;
import com.gzc.just.play.last.war.centralserver.service.MatchmakingService;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 匹配处理器
 * 处理玩家匹配相关的消息，如开始匹配、取消匹配等
 */
@Component
public class MatchmakingHandler implements SimpleMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(MatchmakingHandler.class);
    
    @Autowired
    private MatchmakingService matchmakingService;
    
    private static final int MATCHMAKING = 3003;
    
    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        // 从上下文中获取玩家ID
        io.netty.util.AttributeKey<Long> playerIdKey = io.netty.util.AttributeKey.valueOf("playerId");
        Long playerId = ctx.channel().attr(playerIdKey).get();
        if (playerId == null) {
            logger.error("Player ID not found in context, cannot process matchmaking message");
            return;
        }
        
        // 从消息中解析操作类型
        String operation = extractOperation(message);
        
        switch (operation) {
            case "startMatchmaking":
                handleStartMatchmaking(playerId, message, ctx);
                break;
            case "cancelMatchmaking":
                handleCancelMatchmaking(playerId, ctx);
                break;
            case "getMatchmakingStatus":
                handleGetMatchmakingStatus(playerId, ctx);
                break;
            default:
                logger.warn("Unknown matchmaking operation: {}", operation);
                break;
        }
    }
    
    /**
     * 处理开始匹配请求
     */
    private void handleStartMatchmaking(Long playerId, Object message, ChannelHandlerContext ctx) {
        // 从消息中解析匹配参数
        Map<String, Object> matchParams = extractMatchParams(message);
        
        // 开始匹配
        String matchId = matchmakingService.startMatchmaking(playerId, matchParams);
        
        // 发送开始匹配响应
        if (matchId != null) {
            sendStartMatchmakingResponse(ctx, matchId, true, "Matchmaking started successfully");
            logger.info("Player {} started matchmaking with match ID: {}", playerId, matchId);
        } else {
            sendStartMatchmakingResponse(ctx, null, false, "Failed to start matchmaking");
            logger.warn("Failed to start matchmaking for player: {}", playerId);
        }
    }
    
    /**
     * 处理取消匹配请求
     */
    private void handleCancelMatchmaking(Long playerId, ChannelHandlerContext ctx) {
        // 取消匹配
        if (matchmakingService.cancelMatchmaking(playerId)) {
            sendCancelMatchmakingResponse(ctx, true, "Matchmaking cancelled successfully");
            logger.info("Player {} cancelled matchmaking", playerId);
        } else {
            sendCancelMatchmakingResponse(ctx, false, "Failed to cancel matchmaking");
            logger.warn("Failed to cancel matchmaking for player: {}", playerId);
        }
    }
    
    /**
     * 处理获取匹配状态请求
     */
    private void handleGetMatchmakingStatus(Long playerId, ChannelHandlerContext ctx) {
        // 获取匹配状态
        Map<String, Object> matchStatus = matchmakingService.getMatchmakingStatus(playerId);
        
        // 发送匹配状态响应
        if (matchStatus != null) {
            sendMatchmakingStatusResponse(ctx, matchStatus, true, "Matchmaking status retrieved");
            logger.info("Retrieved matchmaking status for player: {}", playerId);
        } else {
            sendMatchmakingStatusResponse(ctx, null, false, "Not currently matchmaking");
            logger.info("Player {} is not currently matchmaking", playerId);
        }
    }
    
    private String extractOperation(Object message) {
        // 实际实现中应该从消息对象中解析操作类型
        // 这里返回示例值
        return "startMatchmaking";
    }
    
    private Map<String, Object> extractMatchParams(Object message) {
        // 实际实现中应该从消息对象中解析匹配参数
        // 这里返回示例值
        return Map.of(
            "gameMode", "normal",
            "mapType", "standard",
            "maxPlayers", 10,
            "skillLevel", 50
        );
    }
    
    private void sendStartMatchmakingResponse(ChannelHandlerContext ctx, String matchId, 
                                             boolean success, String message) {
        // 实际实现中应该构造并发送开始匹配响应消息
        logger.info("Sending start matchmaking response: success={}, message={}, matchId={}", 
                   success, message, matchId);
    }
    
    private void sendCancelMatchmakingResponse(ChannelHandlerContext ctx, boolean success, String message) {
        // 实际实现中应该构造并发送取消匹配响应消息
        logger.info("Sending cancel matchmaking response: success={}, message={}", success, message);
    }
    
    private void sendMatchmakingStatusResponse(ChannelHandlerContext ctx, Map<String, Object> matchStatus, 
                                             boolean success, String message) {
        // 实际实现中应该构造并发送匹配状态响应消息
        logger.info("Sending matchmaking status response: success={}, message={}", success, message);
        
        // 示例：打印匹配状态内容（实际实现中应该将状态序列化为响应消息）
        if (success && matchStatus != null) {
            logger.debug("Matchmaking status content:");
            for (Map.Entry<String, Object> entry : matchStatus.entrySet()) {
                logger.debug("{}: {}", entry.getKey(), entry.getValue());
            }
        }
    }

    @Override
    public int getMessageId() {
        return MATCHMAKING;
    }
    
    @Override
    public String getName() {
        return "MatchmakingHandler";
    }
    
    @Override
    public MessageDeserializer getDeserializer() {
        // 返回反序列化器
        return new ProtobufDeserializer<>(Object.class, MATCHMAKING, bytes -> {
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