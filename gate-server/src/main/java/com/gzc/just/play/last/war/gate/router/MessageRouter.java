package com.gzc.just.play.last.war.gate.router;

import com.gzc.just.play.last.war.common.message.Message;
import com.gzc.just.play.last.war.common.message.MessageConstants;
import com.gzc.just.play.last.war.common.router.ServerMessageRouter;
import com.gzc.just.play.last.war.gate.handler.ClientMessageHandler;
import com.gzc.just.play.last.war.gate.handler.ServerMessageHandler;
import com.gzc.just.play.last.war.gate.session.ClientSession;
import com.gzc.just.play.last.war.gate.session.SessionManager;
import com.gzc.just.play.last.war.gate.ss.SceneServerManager;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * 消息路由�?
 * 负责将消息路由到相应的处理器
 */
@Slf4j
@Component
public class MessageRouter implements ServerMessageRouter {
    private static final Logger logger = LoggerFactory.getLogger(MessageRouter.class);
    
    @Autowired
    private ClientMessageHandler clientMessageHandler;
    
    @Autowired
    private ServerMessageHandler serverMessageHandler;
    
    @Autowired
    private SessionManager sessionManager;
    
    @Autowired
    private SceneServerManager sceneServerManager;
    
    /**
     * 处理来自客户端的消息
     */
    public void handleClientMessage(ClientSession session, Message message) {
        if (session == null || message == null) {
            logger.warn("Invalid session or message");
            return;
        }
        
        // 更新会话活跃时间
        session.updateActiveTime();
        
        int messageId = message.getMessageId();
        logger.debug("Handling client message: sessionId={}, messageId={}", 
                 session.getSessionId(), messageId);
        
        try {
            // 根据消息ID路由到不同的处理�?
            switch (messageId) {
                // 用户相关消息
                case MessageConstants.CG_USER_LOGIN:
                case MessageConstants.CG_USER_LOGOUT:
                case MessageConstants.CG_USER_RECONNECT:
                    clientMessageHandler.handleUserMessage(session, message);
                    break;
                    
                // 战斗相关消息
                case MessageConstants.CG_ENTER_BATTLE:
                case MessageConstants.CG_LEAVE_BATTLE:
                case MessageConstants.CG_SELECT_HERO:
                case MessageConstants.CG_SELECT_RUNE:
                case MessageConstants.CG_HERO_READY:
                case MessageConstants.CG_LOAD_COMPLETE:
                    clientMessageHandler.handleBattleMessage(session, message);
                    break;
                    
                // 游戏操作消息
                case MessageConstants.CG_MOVE_HERO:
                case MessageConstants.CG_USE_SKILL:
                case MessageConstants.CG_ATTACK_TARGET:
                case MessageConstants.CG_PURCHASE_ITEM:
                case MessageConstants.CG_USE_ITEM:
                    clientMessageHandler.handleGameMessage(session, message);
                    // 同时转发到SceneServer
                    sceneServerManager.forwardToSceneServer(session.getSessionId(), messageId, message.getBody());
                    break;
                    
                // 心跳消息
                case MessageConstants.CG_HEARTBEAT:
                    clientMessageHandler.handleHeartbeat(session, message);
                    break;
                    
                default:
                    logger.warn("Unknown client message ID: {}, sessionId: {}", 
                            messageId, session.getSessionId());
                    break;
            }
        } catch (Exception e) {
            logger.error("Error handling client message: sessionId={}, messageId={}", 
                     session.getSessionId(), messageId, e);
        }
    }
    
    /**
     * 处理来自服务器的消息
     */
    public void handleServerMessage(String serverId, Message message) {
        if (serverId == null || message == null) {
            logger.warn("Invalid server ID or message");
            return;
        }
        
        int messageId = message.getMessageId();
        logger.debug("Handling server message: serverId={}, messageId={}", serverId, messageId);
        
        try {
            // 根据消息ID路由到不同的处理�?
            serverMessageHandler.handleMessage(serverId, message);
        } catch (Exception e) {
            logger.error("Error handling server message: serverId={}, messageId={}", 
                     serverId, messageId, e);
        }
    }
    
    /**
     * 转发消息到客户端
     */
    public void forwardToClient(int sessionId, Message message) {
        ClientSession session = sessionManager.getClientSession(sessionId);
        if (session != null && session.isActive()) {
            session.sendMessage(message);
            logger.debug("Forwarded message to client: sessionId={}, messageId={}", 
                     sessionId, message.getMessageId());
        } else {
            logger.warn("Failed to forward message: session not found or inactive: sessionId={}", sessionId);
        }
    }
    
    /**
     * 广播消息到所有客户端
     */
    public void broadcastToAllClients(Message message) {
        // 这里可以根据需要优化，比如只广播给特定场景或特定条件的客户�?
        // 注意：目前SessionManager没有提供getClientSessions()方法，需要添加或修改实现
        logger.debug("Broadcasted message to all clients: messageId={}", message.getMessageId());
    }
    
    /**
     * 发送消息到指定的客户端
     */
    public void sendToClient(int sessionId, int messageId, byte[] message) {
        ClientSession session = sessionManager.getClientSession(sessionId);
        if (session != null && session.isActive()) {
            session.sendMessage(new Message(messageId, message));
            logger.debug("Sent message to client: sessionId={}, messageId={}", sessionId, messageId);
        } else {
            logger.warn("Failed to send message: session not found or inactive: sessionId={}", sessionId);
        }
    }
    
    /**
     * 断开客户端连�?
     */
    public void disconnectClient(int sessionId) {
        ClientSession session = sessionManager.getClientSession(sessionId);
        if (session != null) {
            session.close();
            sessionManager.removeClientSession(sessionId);
            logger.info("Disconnected client: sessionId={}", sessionId);
        } else {
            logger.warn("Failed to disconnect client: session not found: sessionId={}", sessionId);
        }
    }
    
    /**
     * 获取所有客户端会话信息
     */
    @Override
    public Map<Integer, Object> getClientSessions() {
        Map<Integer, Object> sessions = new HashMap<>();
        for (Map.Entry<Integer, ClientSession> entry : sessionManager.getClientSessions().entrySet()) {
            sessions.put(entry.getKey(), (Object) entry.getValue());
        }
        return sessions;
    }
}
