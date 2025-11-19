package com.gzc.just.play.last.war.sceneserver.handler;

import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.serializer.ProtobufDeserializer;
import com.gzc.just.play.last.war.common.serializer.MessageDeserializer;
import com.gzc.just.play.last.war.sceneserver.battle.BattleManager;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * 加入战斗处理器
 * 处理加入战斗的消息
 */
@Component
public class JoinBattleHandler implements SimpleMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(JoinBattleHandler.class);
    
    @Autowired
    private BattleManager battleManager;
    
    private static final int JOIN_BATTLE = 1002;
    
    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        // 从上下文中获取玩家ID
        io.netty.util.AttributeKey<Long> playerIdKey = io.netty.util.AttributeKey.valueOf("playerId");
        Long playerId = ctx.channel().attr(playerIdKey).get();
        if (playerId == null) {
            logger.error("Player ID not found in context, cannot process join battle message");
            return;
        }
        
        // 从消息中解析战斗ID
        long battleId = extractBattleId(message);
        if (battleId <= 0) {
            sendJoinBattleResponse(ctx, false, "Invalid battle ID");
            return;
        }
        
        // 获取玩家名称
        String playerName = extractPlayerName(message, "Player" + playerId);
        
        // 将玩家加入战斗
        if (battleManager.addPlayerToBattle(playerId, playerName, battleId)) {
            // 发送加入成功响应
            sendJoinBattleResponse(ctx, true, "Joined battle successfully");
            
            logger.info("Player {} joined battle: {}", playerId, battleId);
        } else {
            // 发送加入失败响应
            sendJoinBattleResponse(ctx, false, "Failed to join battle");
            
            logger.warn("Player {} failed to join battle: {}", playerId, battleId);
        }
    }
    
    private long extractBattleId(Object message) {
        // 实际实现中应该从消息对象中解析战斗ID
        // 这里返回示例值
        return 0;
    }
    
    private String extractPlayerName(Object message, String defaultValue) {
        // 实际实现中应该从消息对象中解析玩家名称
        // 这里返回示例值
        return defaultValue;
    }
    
    private void sendJoinBattleResponse(ChannelHandlerContext ctx, boolean success, String message) {
        // 实际实现中应该构造并发送加入战斗响应消息
        logger.info("Sending join battle response: success={}, message={}", success, message);
    }

    @Override
    public int getMessageId() {
        return JOIN_BATTLE;
    }
    
    @Override
    public String getName() {
        return "JoinBattleHandler";
    }
    
    @Override
    public MessageDeserializer getDeserializer() {
        // 返回反序列化器
        return new ProtobufDeserializer<>(Object.class, JOIN_BATTLE, bytes -> {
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