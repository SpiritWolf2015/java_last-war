package com.gzc.just.play.last.war.sceneserver.service;

import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.util.BattleMessageParser;
import com.gzc.just.play.last.war.common.handler.VirtualThreadServerFramework;
import io.netty.channel.ChannelHandlerContext;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 战斗消息路由服务
 * 负责将消息路由到正确的处理组件：BattleSession 或 VirtualThreadServerFramework
 */
@Service
public class BattleMessageRoutingService {
    private static final Logger logger = LoggerFactory.getLogger(BattleMessageRoutingService.class);
    
    @Autowired
    private EnhancedBattleSessionManager enhancedBattleSessionManager;
    
    @Autowired
    private BattleMessageParser battleMessageParser;
    
    @Autowired(required = false)
    private VirtualThreadServerFramework virtualThreadServerFramework;
    
    @Autowired
    private BattleMessageService battleMessageService;

    /**
     * 处理创建战斗的特殊消息
     */
    public boolean routeCreateBattleMessage(ChannelHandlerContext ctx, int messageId, byte[] messageData) {
        Long userId = battleMessageParser.extractUserIdFromMessage(messageId, messageData, ctx);
        
        // userId 主要用于日志，可为空；不应阻塞战斗创建
        boolean success = battleMessageService.handleCreateBattle(ctx, userId, messageId, messageData);
        if (!success) {
            logger.error("Failed to handle create battle request{}", userId != null ? (" for user: " + userId) : "");
        }
        
        return success;
    }

}