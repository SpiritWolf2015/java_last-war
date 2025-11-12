package com.gzc.just.play.last.war.gate.handler;

import com.gzc.just.play.last.war.common.message.Message;
import com.gzc.just.play.last.war.common.message.MessageConstants;
import com.gzc.just.play.last.war.gate.session.ClientSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * 瀹㈡埛绔秷鎭鐞嗗櫒
 */
@Component
public class ClientMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(ClientMessageHandler.class);
    
    @Autowired
    private com.gzc.just.play.last.war.gate.login.SimpleLoginHandler simpleLoginHandler;
    
    /**
     * 澶勭悊鐢ㄦ埛鐩稿叧娑堟伅
     */
    public void handleUserMessage(ClientSession session, Message message) {
        int messageId = message.getMessageId();
        
        switch (messageId) {
            case MessageConstants.CG_USER_LOGIN:
                simpleLoginHandler.channelRead0(null, message);
                break;
                
            case MessageConstants.CG_USER_LOGOUT:
                handleUserLogout(session, message);
                break;
                
            case MessageConstants.CG_USER_RECONNECT:
                handleUserReconnect(session, message);
                break;
                
            default:
                logger.warn("Unknown user message ID: {}", messageId);
                break;
        }
    }
    
    /**
     * 澶勭悊鎴樻枟鐩稿叧娑堟伅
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
                logger.warn("Unknown battle message ID: {}", messageId);
                break;
        }
    }
    
    /**
     * 澶勭悊娓告垙鎿嶄綔娑堟伅
     */
    public void handleGameMessage(ClientSession session, Message message) {
        int messageId = message.getMessageId();
        
        // 娓告垙鎿嶄綔娑堟伅鐩存帴杞彂鍒板満鏅湇鍔″櫒
        forwardToSceneServer(session, message);
    }
    
    /**
     * 澶勭悊蹇冭烦娑堟伅
     */
    public void handleHeartbeat(ClientSession session, Message message) {
        // 鍒涘缓蹇冭烦鍝嶅簲
        Message response = new Message(MessageConstants.GS_HEARTBEAT_RESP, null);
        session.sendMessage(response);
    }
    
    /**
     * 澶勭悊鐢ㄦ埛鐧诲綍
     */
    private void handleUserLogin(ClientSession session, Message message) {
        try {
            // 瑙ｆ瀽鐧诲綍娑堟伅
            String loginInfo = new String(message.getBody(), StandardCharsets.UTF_8);
            logger.info("User login: sessionId={}, loginInfo={}", session.getSessionId(), loginInfo);
            
            // 杩欓噷搴旇楠岃瘉鐢ㄦ埛鍚嶅拰瀵嗙爜
            // 绠€鍖栧鐞嗭紝鐩存帴璁よ瘉鎴愬姛
            String username = "user" + session.getSessionId();
            long userId = 1000 + session.getSessionId();
            String token = "token" + System.currentTimeMillis();
            
            // 鏇存柊浼氳瘽璁よ瘉淇℃伅
            session.setUsername(username);
            session.setUserId(userId);
            session.setToken(token);
            session.setAuthenticated(true);
            
            // 鍒涘缓鐧诲綍鍝嶅簲
            String responseInfo = "{\"success\":true,\"userId\":" + userId + ",\"token\":\"" + token + "\"}";
            byte[] responseData = responseInfo.getBytes(StandardCharsets.UTF_8);
            
            Message response = new Message(MessageConstants.GS_USER_LOGIN_RESP, responseData);
            session.sendMessage(response);
            
            // TODO: 灏嗙敤鎴蜂俊鎭彂閫佸埌涓績鏈嶅姟鍣?
            
        } catch (Exception e) {
            logger.error("Error handling user login", e);
            sendErrorResponse(session, MessageConstants.GS_USER_LOGIN_RESP, "Login failed");
        }
    }
    
    /**
     * 澶勭悊鐢ㄦ埛鐧诲嚭
     */
    private void handleUserLogout(ClientSession session, Message message) {
        logger.info("User logout: sessionId={}, username={}", session.getSessionId(), session.getUsername());
        
        // 鍒涘缓鐧诲嚭鍝嶅簲
        Message response = new Message(MessageConstants.GS_USER_LOGOUT_RESP, null);
        session.sendMessage(response);
        
        // 鍏抽棴浼氳瘽
        session.close();
    }
    
    /**
     * 澶勭悊鐢ㄦ埛閲嶈繛
     */
    private void handleUserReconnect(ClientSession session, Message message) {
        try {
            // 瑙ｆ瀽閲嶈繛娑堟伅
            String reconnectInfo = new String(message.getBody(), StandardCharsets.UTF_8);
            logger.info("User reconnect: sessionId={}, reconnectInfo={}", session.getSessionId(), reconnectInfo);
            
            // TODO: 楠岃瘉閲嶈繛浠ょ墝
            
            // 鍒涘缓閲嶈繛鍝嶅簲
            String responseInfo = "{\"success\":true}";
            byte[] responseData = responseInfo.getBytes(StandardCharsets.UTF_8);
            
            Message response = new Message(MessageConstants.GS_USER_RECONNECT_RESP, responseData);
            session.sendMessage(response);
            
            // 澧炲姞閲嶈繛娆℃暟
            session.setReconnectCount(session.getReconnectCount() + 1);
            
        } catch (Exception e) {
            logger.error("Error handling user reconnect", e);
            sendErrorResponse(session, MessageConstants.GS_USER_RECONNECT_RESP, "Reconnect failed");
        }
    }
    
    /**
     * 澶勭悊杩涘叆鎴樻枟
     */
    private void handleEnterBattle(ClientSession session, Message message) {
        logger.info("Enter battle: sessionId={}, username={}", session.getSessionId(), session.getUsername());
        
        // TODO: 灏嗚姹傝浆鍙戝埌鍦烘櫙鏈嶅姟鍣ㄦ垨鎴樻枟绠＄悊鍣?
        
        // 鍒涘缓鍝嶅簲
        String responseInfo = "{\"success\":true,\"battleId\":" + (System.currentTimeMillis() % 10000) + "}";
        byte[] responseData = responseInfo.getBytes(StandardCharsets.UTF_8);
        
        Message response = new Message(MessageConstants.GS_ENTER_BATTLE_RESP, responseData);
        session.sendMessage(response);
    }
    
    /**
     * 澶勭悊绂诲紑鎴樻枟
     */
    private void handleLeaveBattle(ClientSession session, Message message) {
        logger.info("Leave battle: sessionId={}, username={}", session.getSessionId(), session.getUsername());
        
        // TODO: 灏嗚姹傝浆鍙戝埌鍦烘櫙鏈嶅姟鍣ㄦ垨鎴樻枟绠＄悊鍣?
        
        // 鍒涘缓鍝嶅簲
        Message response = new Message(MessageConstants.GS_LEAVE_BATTLE_RESP, null);
        session.sendMessage(response);
    }
    
    /**
     * 澶勭悊閫夋嫨鑻遍泟
     */
    private void handleSelectHero(ClientSession session, Message message) {
        try {
            String heroInfo = new String(message.getBody(), StandardCharsets.UTF_8);
            logger.info("Select hero: sessionId={}, heroInfo={}", session.getSessionId(), heroInfo);
            
            // TODO: 灏嗚姹傝浆鍙戝埌鍦烘櫙鏈嶅姟鍣?
            
            // 鍒涘缓鍝嶅簲
            String responseInfo = "{\"success\":true}";
            byte[] responseData = responseInfo.getBytes(StandardCharsets.UTF_8);
            
            Message response = new Message(MessageConstants.GS_SELECT_HERO_RESP, responseData);
            session.sendMessage(response);
            
        } catch (Exception e) {
            logger.error("Error handling select hero", e);
            sendErrorResponse(session, MessageConstants.GS_SELECT_HERO_RESP, "Select hero failed");
        }
    }
    
    /**
     * 澶勭悊閫夋嫨绗︽枃
     */
    private void handleSelectRune(ClientSession session, Message message) {
        try {
            String runeInfo = new String(message.getBody(), StandardCharsets.UTF_8);
            logger.info("Select rune: sessionId={}, runeInfo={}", session.getSessionId(), runeInfo);
            
            // TODO: 灏嗚姹傝浆鍙戝埌鍦烘櫙鏈嶅姟鍣?
            
            // 鍒涘缓鍝嶅簲
            String responseInfo = "{\"success\":true}";
            byte[] responseData = responseInfo.getBytes(StandardCharsets.UTF_8);
            
            Message response = new Message(MessageConstants.GS_SELECT_RUNE_RESP, responseData);
            session.sendMessage(response);
            
        } catch (Exception e) {
            logger.error("Error handling select rune", e);
            sendErrorResponse(session, MessageConstants.GS_SELECT_RUNE_RESP, "Select rune failed");
        }
    }
    
    /**
     * 澶勭悊鑻遍泟鍑嗗
     */
    private void handleHeroReady(ClientSession session, Message message) {
        logger.info("Hero ready: sessionId={}, username={}", session.getSessionId(), session.getUsername());
        
        // TODO: 灏嗚姹傝浆鍙戝埌鍦烘櫙鏈嶅姟鍣?
    }
    
    /**
     * 澶勭悊鍔犺浇瀹屾垚
     */
    private void handleLoadComplete(ClientSession session, Message message) {
        logger.info("Load complete: sessionId={}, username={}", session.getSessionId(), session.getUsername());
        
        // TODO: 灏嗚姹傝浆鍙戝埌鍦烘櫙鏈嶅姟鍣?
    }
    
    /**
     * 杞彂娑堟伅鍒板満鏅湇鍔″櫒
     */
    private void forwardToSceneServer(ClientSession session, Message message) {
        // TODO: 瀹炵幇娑堟伅杞彂鍒板満鏅湇鍔″櫒鐨勯€昏緫
        logger.debug("Forwarding message to scene server: sessionId={}, messageId={}", 
                 session.getSessionId(), message.getMessageId());
    }
    
    /**
     * 鍙戦€侀敊璇搷搴?
     */
    private void sendErrorResponse(ClientSession session, int messageId, String errorMsg) {
        try {
            String responseInfo = "{\"success\":false,\"errorMsg\":\"" + errorMsg + "\"}";
            byte[] responseData = responseInfo.getBytes(StandardCharsets.UTF_8);
            
            Message response = new Message(messageId, responseData);
            session.sendMessage(response);
        } catch (Exception e) {
            logger.error("Error sending error response", e);
        }
    }
}
