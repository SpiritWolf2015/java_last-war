package com.gzc.just.play.last.war.sceneserver.handler;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.sceneserver.service.BattleMessageRoutingService;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 创建战斗处理器
 * 重构版本：使用BattleMessageRoutingService处理消息
 * 处理创建战斗的消息
 */
@org.springframework.stereotype.Component
@MessageHandler(serverTypes = MessageHandler.ServerType.SCENE_SERVER, peer = MessageHandler.MessagePeer.CS)
public class CreateBattleHandler implements SimpleMessageHandler {

    private static final Logger logger = LoggerFactory.getLogger(CreateBattleHandler.class);
    
    @Autowired
    private BattleMessageRoutingService battleMessageRoutingService;
    
    private static final int CREATE_BATTLE = com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS.MsgId.eMsgToSSFromCS_CreateBattle_VALUE;

    
    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        try {
            // 规范化消息为原始字节
            byte[] messageBytes;
            if (message instanceof byte[] bytes) {
                messageBytes = bytes;
            } else if (message instanceof com.google.protobuf.MessageLite msgLite) {
                messageBytes = msgLite.toByteArray();
            } else {
                logger.error("Unsupported message type for create battle: {}", message.getClass() != null ? message.getClass().getName() : "null");
                return;
            }
            
            // 使用消息路由服务处理创建战斗消息（无需依赖 ctx 中的 playerId）
            boolean success = battleMessageRoutingService.routeCreateBattleMessage(ctx, CREATE_BATTLE, messageBytes);
            
            if (!success) {
                logger.error("Failed to handle create battle message");
            }
            
        } catch (Exception e) {
            logger.error("Error handling create battle message", e);
        }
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
    public Logger getLogger() {
        return logger;
    }
}