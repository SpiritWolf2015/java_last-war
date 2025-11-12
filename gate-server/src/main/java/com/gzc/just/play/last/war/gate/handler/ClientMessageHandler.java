package com.gzc.just.play.last.war.gate.handler;

import com.gzc.just.play.last.war.common.message.Message;
import com.gzc.just.play.last.war.common.message.MessageConstants;
import com.gzc.just.play.last.war.gate.session.ClientSession;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * 客户端消息处理器
 */
@Slf4j
@Component
public class ClientMessageHandler {
    
    /**
     * 处理用户相关消息
     */
    public void handleUserMessage(ClientSession session, Message message) {
        int messageId = message.getMessageId();
        
        switch (messageId) {
            case MessageConstants.CG_USER_LOGIN:
                handleUserLogin(session, message);
                break;
                
            case MessageConstants.CG_USER_LOGOUT:
                handleUserLogout(session, message);
                break;
                
            case MessageConstants.CG_USER_RECONNECT:
                handleUserReconnect(session, message);
                break;
                
            default:
                log.warn("Unknown user message ID: {}", messageId);
                break;
        }
    }
    
    /**
     * 处理战斗相关消息
     */
    public void handleBattleMessage(ClientSession session, Message message) {
        int messageId = message.getMessageId();
        
        switch (messageId) {
            case MessageConstants.CG_ENTER_BATTLE:
                handleEnterBattle(session, message);
                break;
                
            case MessageConstants.CG_LEAVE_BATTLE:
                handleLeaveBattle(session, message);
                break;
                
            case MessageConstants.CG_SELECT_HERO:
                handleSelectHero(session, message);
                break;
                
            case MessageConstants.CG_SELECT_RUNE:
                handleSelectRune(session, message);
                break;
                
            case MessageConstants.CG_HERO_READY:
                handleHeroReady(session, message);
                break;
                
            case MessageConstants.CG_LOAD_COMPLETE:
                handleLoadComplete(session, message);
                break;
                
            default:
                log.warn("Unknown battle message ID: {}", messageId);
                break;
        }
    }
    
    /**
     * 处理游戏操作消息
     */
    public void handleGameMessage(ClientSession session, Message message) {
        int messageId = message.getMessageId();
        
        // 游戏操作消息直接转发到场景服务器
        forwardToSceneServer(session, message);
    }
    
    /**
     * 处理心跳消息
     */
    public void handleHeartbeat(ClientSession session, Message message) {
        // 创建心跳响应
        Message response = new Message(MessageConstants.GS_HEARTBEAT_RESP, null);
        session.sendMessage(response);
    }
    
    /**
     * 处理用户登录
     */
    private void handleUserLogin(ClientSession session, Message message) {
        try {
            // 解析登录消息
            String loginInfo = new String(message.getBody(), StandardCharsets.UTF_8);
            log.info("User login: sessionId={}, loginInfo={}", session.getSessionId(), loginInfo);
            
            // 这里应该验证用户名和密码
            // 简化处理，直接认证成功
            String username = "user" + session.getSessionId();
            long userId = 1000 + session.getSessionId();
            String token = "token" + System.currentTimeMillis();
            
            // 更新会话认证信息
            session.setUsername(username);
            session.setUserId(userId);
            session.setToken(token);
            session.setAuthenticated(true);
            
            // 创建登录响应
            String responseInfo = "{\"success\":true,\"userId\":" + userId + ",\"token\":\"" + token + "\"}";
            byte[] responseData = responseInfo.getBytes(StandardCharsets.UTF_8);
            
            Message response = new Message(MessageConstants.GS_USER_LOGIN_RESP, responseData);
            session.sendMessage(response);
            
            // TODO: 将用户信息发送到中心服务器
            
        } catch (Exception e) {
            log.error("Error handling user login", e);
            sendErrorResponse(session, MessageConstants.GS_USER_LOGIN_RESP, "Login failed");
        }
    }
    
    /**
     * 处理用户登出
     */
    private void handleUserLogout(ClientSession session, Message message) {
        log.info("User logout: sessionId={}, username={}", session.getSessionId(), session.getUsername());
        
        // 创建登出响应
        Message response = new Message(MessageConstants.GS_USER_LOGOUT_RESP, null);
        session.sendMessage(response);
        
        // 关闭会话
        session.close();
    }
    
    /**
     * 处理用户重连
     */
    private void handleUserReconnect(ClientSession session, Message message) {
        try {
            // 解析重连消息
            String reconnectInfo = new String(message.getBody(), StandardCharsets.UTF_8);
            log.info("User reconnect: sessionId={}, reconnectInfo={}", session.getSessionId(), reconnectInfo);
            
            // TODO: 验证重连令牌
            
            // 创建重连响应
            String responseInfo = "{\"success\":true}";
            byte[] responseData = responseInfo.getBytes(StandardCharsets.UTF_8);
            
            Message response = new Message(MessageConstants.GS_USER_RECONNECT_RESP, responseData);
            session.sendMessage(response);
            
            // 增加重连次数
            session.setReconnectCount(session.getReconnectCount() + 1);
            
        } catch (Exception e) {
            log.error("Error handling user reconnect", e);
            sendErrorResponse(session, MessageConstants.GS_USER_RECONNECT_RESP, "Reconnect failed");
        }
    }
    
    /**
     * 处理进入战斗
     */
    private void handleEnterBattle(ClientSession session, Message message) {
        log.info("Enter battle: sessionId={}, username={}", session.getSessionId(), session.getUsername());
        
        // TODO: 将请求转发到场景服务器或战斗管理器
        
        // 创建响应
        String responseInfo = "{\"success\":true,\"battleId\":" + (System.currentTimeMillis() % 10000) + "}";
        byte[] responseData = responseInfo.getBytes(StandardCharsets.UTF_8);
        
        Message response = new Message(MessageConstants.GS_ENTER_BATTLE_RESP, responseData);
        session.sendMessage(response);
    }
    
    /**
     * 处理离开战斗
     */
    private void handleLeaveBattle(ClientSession session, Message message) {
        log.info("Leave battle: sessionId={}, username={}", session.getSessionId(), session.getUsername());
        
        // TODO: 将请求转发到场景服务器或战斗管理器
        
        // 创建响应
        Message response = new Message(MessageConstants.GS_LEAVE_BATTLE_RESP, null);
        session.sendMessage(response);
    }
    
    /**
     * 处理选择英雄
     */
    private void handleSelectHero(ClientSession session, Message message) {
        try {
            String heroInfo = new String(message.getBody(), StandardCharsets.UTF_8);
            log.info("Select hero: sessionId={}, heroInfo={}", session.getSessionId(), heroInfo);
            
            // TODO: 将请求转发到场景服务器
            
            // 创建响应
            String responseInfo = "{\"success\":true}";
            byte[] responseData = responseInfo.getBytes(StandardCharsets.UTF_8);
            
            Message response = new Message(MessageConstants.GS_SELECT_HERO_RESP, responseData);
            session.sendMessage(response);
            
        } catch (Exception e) {
            log.error("Error handling select hero", e);
            sendErrorResponse(session, MessageConstants.GS_SELECT_HERO_RESP, "Select hero failed");
        }
    }
    
    /**
     * 处理选择符文
     */
    private void handleSelectRune(ClientSession session, Message message) {
        try {
            String runeInfo = new String(message.getBody(), StandardCharsets.UTF_8);
            log.info("Select rune: sessionId={}, runeInfo={}", session.getSessionId(), runeInfo);
            
            // TODO: 将请求转发到场景服务器
            
            // 创建响应
            String responseInfo = "{\"success\":true}";
            byte[] responseData = responseInfo.getBytes(StandardCharsets.UTF_8);
            
            Message response = new Message(MessageConstants.GS_SELECT_RUNE_RESP, responseData);
            session.sendMessage(response);
            
        } catch (Exception e) {
            log.error("Error handling select rune", e);
            sendErrorResponse(session, MessageConstants.GS_SELECT_RUNE_RESP, "Select rune failed");
        }
    }
    
    /**
     * 处理英雄准备
     */
    private void handleHeroReady(ClientSession session, Message message) {
        log.info("Hero ready: sessionId={}, username={}", session.getSessionId(), session.getUsername());
        
        // TODO: 将请求转发到场景服务器
    }
    
    /**
     * 处理加载完成
     */
    private void handleLoadComplete(ClientSession session, Message message) {
        log.info("Load complete: sessionId={}, username={}", session.getSessionId(), session.getUsername());
        
        // TODO: 将请求转发到场景服务器
    }
    
    /**
     * 转发消息到场景服务器
     */
    private void forwardToSceneServer(ClientSession session, Message message) {
        // TODO: 实现消息转发到场景服务器的逻辑
        log.debug("Forwarding message to scene server: sessionId={}, messageId={}", 
                 session.getSessionId(), message.getMessageId());
    }
    
    /**
     * 发送错误响应
     */
    private void sendErrorResponse(ClientSession session, int messageId, String errorMsg) {
        try {
            String responseInfo = "{\"success\":false,\"errorMsg\":\"" + errorMsg + "\"}";
            byte[] responseData = responseInfo.getBytes(StandardCharsets.UTF_8);
            
            Message response = new Message(messageId, responseData);
            session.sendMessage(response);
        } catch (Exception e) {
            log.error("Error sending error response", e);
        }
    }
}