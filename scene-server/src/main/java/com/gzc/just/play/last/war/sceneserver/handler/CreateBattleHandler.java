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
 * 创建战斗处理器
 * 处理创建战斗的消息
 */
@Component
public class CreateBattleHandler implements SimpleMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(CreateBattleHandler.class);
    
    @Autowired
    private BattleManager battleManager;
    
    private static final int CREATE_BATTLE = 1001;
    
    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        // 从上下文中获取玩家ID
        io.netty.util.AttributeKey<Long> playerIdKey = io.netty.util.AttributeKey.valueOf("playerId");
        Long playerId = ctx.channel().attr(playerIdKey).get();
        if (playerId == null) {
            logger.error("Player ID not found in context, cannot process create battle message");
            return;
        }
        
        // 从消息中解析战斗名称
        String battleName = extractBattleName(message);
        if (battleName == null || battleName.trim().isEmpty()) {
            battleName = "Battle-" + System.currentTimeMillis();
        }
        
        // 创建新战斗
        long battleId = battleManager.createBattle(battleName);
        if (battleId > 0) {
            // 将创建者加入战斗
            String playerName = extractPlayerName(message, "Player" + playerId);
            battleManager.addPlayerToBattle(playerId, playerName, battleId);
            
            // 发送创建成功响应
            sendCreateBattleResponse(ctx, battleId, true, "Battle created successfully");
            
            logger.info("Player {} created and joined battle: {}", playerId, battleId);
        } else {
            // 发送创建失败响应
            sendCreateBattleResponse(ctx, -1, false, "Failed to create battle");
            
            logger.error("Player {} failed to create battle", playerId);
        }
    }
    
    private String extractBattleName(Object message) {
        // 实际实现中应该从消息对象中解析战斗名称
        // 这里返回示例值
        return "DefaultBattle";
    }
    
    private String extractPlayerName(Object message, String defaultValue) {
        // 实际实现中应该从消息对象中解析玩家名称
        // 这里返回示例值
        return defaultValue;
    }
    
    private void sendCreateBattleResponse(ChannelHandlerContext ctx, long battleId, boolean success, String message) {
        // 实际实现中应该构造并发送创建战斗响应消息
        logger.info("Sending create battle response: battleId={}, success={}, message={}", 
                   battleId, success, message);
    }

    @Override
    public int getMessageId() {
        return CREATE_BATTLE;
    }
    
    @Override
    public String getName() {
        return "CreateBattleHandler";
    }
    
    @Override
    public MessageDeserializer getDeserializer() {
        // 返回反序列化器
        return new ProtobufDeserializer<>(Object.class, CREATE_BATTLE, bytes -> {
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