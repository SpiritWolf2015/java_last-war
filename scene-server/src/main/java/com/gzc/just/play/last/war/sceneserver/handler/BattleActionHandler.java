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
 * 战斗操作处理器
 * 处理战斗中的各种操作消息
 */
@Component
public class BattleActionHandler implements SimpleMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(BattleActionHandler.class);
    
    @Autowired
    private BattleManager battleManager;
    
    private static final int BATTLE_ACTION = 1005;
    
    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        // 从上下文中获取玩家ID
        io.netty.util.AttributeKey<Long> playerIdKey = io.netty.util.AttributeKey.valueOf("playerId");
        Long playerId = ctx.channel().attr(playerIdKey).get();
        if (playerId == null) {
            logger.error("Player ID not found in context, cannot process battle action message");
            return;
        }
        
        // 示例：将消息序列化为字节数组并提交到战斗处理器
        byte[] messageBytes = serializeMessage(message);
        int messageId = extractActionType(message);
        
        if (battleManager.handlePlayerMessage(playerId, messageId, messageBytes, ctx)) {
            logger.debug("Submitted battle action {} from player {}", messageId, playerId);
        } else {
            logger.warn("Failed to process battle action {} from player {}", messageId, playerId);
        }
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

    @Override
    public int getMessageId() {
        return BATTLE_ACTION;
    }
    
    @Override
    public String getName() {
        return "BattleActionHandler";
    }
    
    @Override
    public MessageDeserializer getDeserializer() {
        // 返回反序列化器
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