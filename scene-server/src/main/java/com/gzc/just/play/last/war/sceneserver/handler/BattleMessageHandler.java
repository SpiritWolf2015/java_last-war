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
 * 战斗消息处理器
 * 处理与战斗相关的消息，如创建战斗、加入战斗、战斗操作等
 */
@Component
public class BattleMessageHandler implements SimpleMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(BattleMessageHandler.class);
    
    @Autowired
    private BattleManager battleManager;
    
    // 示例消息ID（实际应该从proto文件生成的枚举中获取）
    private static final int CREATE_BATTLE = 1001;
    private static final int JOIN_BATTLE = 1002;
    private static final int LEAVE_BATTLE = 1003;
    private static final int START_BATTLE = 1004;
    private static final int BATTLE_ACTION = 1005;
    
    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        handleMessage(message, ctx);
    }
    
    public void handleMessage(Object message, ChannelHandlerContext ctx) {
        try {
            // 从上下文中获取玩家ID
            io.netty.util.AttributeKey<Long> playerIdKey = io.netty.util.AttributeKey.valueOf("playerId");
            Long playerId = ctx.channel().attr(playerIdKey).get();
            if (playerId == null) {
                logger.error("Player ID not found in context, cannot process battle message");
                return;
            }
            
            // 示例：根据消息类型处理不同的战斗操作
            // 实际实现中，应该根据具体的消息对象进行判断
            int messageType = getMessageTypeFromMessage(message);
            
            switch (messageType) {
                case CREATE_BATTLE:
                    handleCreateBattle(message, playerId, ctx);
                    break;
                    
                case JOIN_BATTLE:
                    handleJoinBattle(message, playerId, ctx);
                    break;
                    
                case LEAVE_BATTLE:
                    handleLeaveBattle(playerId, ctx);
                    break;
                    
                case START_BATTLE:
                    handleStartBattle(playerId, ctx);
                    break;
                    
                case BATTLE_ACTION:
                    handleBattleAction(message, playerId, ctx);
                    break;
                    
                default:
                    logger.warn("Unknown battle message type: {}", messageType);
                    break;
            }
            
        } catch (Exception e) {
            logger.error("Error handling battle message", e);
        }
    }
    
    /**
     * 处理创建战斗消息
     */
    private void handleCreateBattle(Object message, long playerId, ChannelHandlerContext ctx) {
        // 示例：从消息中解析战斗名称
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
    
    /**
     * 处理加入战斗消息
     */
    private void handleJoinBattle(Object message, long playerId, ChannelHandlerContext ctx) {
        // 示例：从消息中解析战斗ID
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
    
    /**
     * 处理离开战斗消息
     */
    private void handleLeaveBattle(long playerId, ChannelHandlerContext ctx) {
        // 将玩家从战斗中移除
        if (battleManager.removePlayerFromBattle(playerId)) {
            // 发送离开成功响应
            sendLeaveBattleResponse(ctx, true, "Left battle successfully");
            
            logger.info("Player {} left battle", playerId);
        } else {
            // 发送离开失败响应
            sendLeaveBattleResponse(ctx, false, "Not in any battle");
            
            logger.warn("Player {} failed to leave battle", playerId);
        }
    }
    
    /**
     * 处理开始战斗消息
     */
    private void handleStartBattle(long playerId, ChannelHandlerContext ctx) {
        // 获取玩家所在的战斗
        Long battleId = battleManager.getPlayerBattleId(playerId);
        if (battleId == null) {
            sendStartBattleResponse(ctx, false, "Not in any battle");
            return;
        }
        
        // 检查玩家是否是战斗创建者（示例：只有创建者可以开始战斗）
        // 在实际实现中，应该有更复杂的权限检查
        if (isBattleCreator(playerId, battleId)) {
            // 开始战斗
            if (battleManager.startBattle(battleId)) {
                // 发送开始成功响应
                sendStartBattleResponse(ctx, true, "Battle started successfully");
                
                logger.info("Player {} started battle: {}", playerId, battleId);
            } else {
                // 发送开始失败响应
                sendStartBattleResponse(ctx, false, "Failed to start battle");
                
                logger.warn("Player {} failed to start battle: {}", playerId, battleId);
            }
        } else {
            // 发送权限不足响应
            sendStartBattleResponse(ctx, false, "Only battle creator can start the battle");
            
            logger.warn("Player {} tried to start battle {} without permission", playerId, battleId);
        }
    }
    
    /**
     * 处理战斗操作消息
     */
    private void handleBattleAction(Object message, long playerId, ChannelHandlerContext ctx) {
        // 示例：将消息序列化为字节数组并提交到战斗处理器
        byte[] messageBytes = serializeMessage(message);
        int messageId = extractActionType(message);
        
        if (battleManager.handlePlayerMessage(playerId, messageId, messageBytes, ctx)) {
            logger.debug("Submitted battle action {} from player {}", messageId, playerId);
        } else {
            logger.warn("Failed to process battle action {} from player {}", messageId, playerId);
        }
    }
    
    // 以下为辅助方法，实际实现中应该根据具体的消息类型进行调整
    
    private int getMessageTypeFromMessage(Object message) {
        // 实际实现中应该从消息对象中解析消息类型
        // 这里返回示例值
        return BATTLE_ACTION;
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
    
    private long extractBattleId(Object message) {
        // 实际实现中应该从消息对象中解析战斗ID
        // 这里返回示例值
        return 0;
    }
    
    private int extractActionType(Object message) {
        // 实际实现中应该从消息对象中解析动作类型
        // 这里返回示例值
        return BATTLE_ACTION;
    }
    
    private byte[] serializeMessage(Object message) {
        // 实际实现中应该将消息对象序列化为字节数组
        // 这里返回示例值
        return new byte[0];
    }
    
    private boolean isBattleCreator(long playerId, long battleId) {
        // 实际实现中应该检查玩家是否是战斗创建者
        // 这里返回示例值
        return true;
    }
    
    // 以下为发送响应消息的方法，实际实现中应该根据具体的消息协议进行调整
    
    private void sendCreateBattleResponse(ChannelHandlerContext ctx, long battleId, boolean success, String message) {
        // 实际实现中应该构造并发送创建战斗响应消息
        logger.info("Sending create battle response: battleId={}, success={}, message={}", 
                   battleId, success, message);
    }
    
    private void sendJoinBattleResponse(ChannelHandlerContext ctx, boolean success, String message) {
        // 实际实现中应该构造并发送加入战斗响应消息
        logger.info("Sending join battle response: success={}, message={}", success, message);
    }
    
    private void sendLeaveBattleResponse(ChannelHandlerContext ctx, boolean success, String message) {
        // 实际实现中应该构造并发送离开战斗响应消息
        logger.info("Sending leave battle response: success={}, message={}", success, message);
    }
    
    private void sendStartBattleResponse(ChannelHandlerContext ctx, boolean success, String message) {
        // 实际实现中应该构造并发送开始战斗响应消息
        logger.info("Sending start battle response: success={}, message={}", success, message);
    }

    @Override
    public int getMessageId() {
        // 这里返回一个通用的消息ID，实际实现中应该为每个消息类型创建单独的处理器
        // 或者使用一个处理器处理多种消息类型
        return BATTLE_ACTION; // 示例：返回战斗操作消息ID
    }
    
    @Override
    public String getName() {
        return "BattleMessageHandler";
    }
    
    @Override
    public MessageDeserializer getDeserializer() {
        // 返回默认的反序列化器，实际应该根据具体消息类型返回对应的反序列化器
        return new ProtobufDeserializer<>(Object.class, BATTLE_ACTION, bytes -> {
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