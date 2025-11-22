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
 * 鍖归厤澶勭悊鍣
 * 澶勭悊鐜╁跺尮閰嶇浉鍏崇殑娑堟伅锛屽傚紑濮嬪尮閰嶃佸彇娑堝尮閰嶇瓑
 */
@Component
public class MatchmakingHandler implements SimpleMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(MatchmakingHandler.class);
    
    @Autowired
    private MatchmakingService matchmakingService;
    
    private static final int MATCHMAKING = 3003;
    
    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        // 浠庝笂涓嬫枃涓鑾峰彇鐜╁禝D
        io.netty.util.AttributeKey<Long> playerIdKey = io.netty.util.AttributeKey.valueOf("playerId");
        Long playerId = ctx.channel().attr(playerIdKey).get();
        if (playerId == null) {
            logger.error("Player ID not found in context, cannot process matchmaking message");
            return;
        }
        
        // 浠庢秷鎭涓瑙ｆ瀽鎿嶄綔绫诲瀷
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
     * 澶勭悊寮濮嬪尮閰嶈锋眰
     */
    private void handleStartMatchmaking(Long playerId, Object message, ChannelHandlerContext ctx) {
        // 浠庢秷鎭涓瑙ｆ瀽鍖归厤鍙傛暟
        Map<String, Object> matchParams = extractMatchParams(message);
        
        // 寮濮嬪尮閰
        String matchId = matchmakingService.startMatchmaking(playerId, matchParams);
        
        // 鍙戦佸紑濮嬪尮閰嶅搷搴
        if (matchId != null) {
            sendStartMatchmakingResponse(ctx, matchId, true, "Matchmaking started successfully");
            logger.info("Player {} started matchmaking with match ID: {}", playerId, matchId);
        } else {
            sendStartMatchmakingResponse(ctx, null, false, "Failed to start matchmaking");
            logger.warn("Failed to start matchmaking for player: {}", playerId);
        }
    }
    
    /**
     * 澶勭悊鍙栨秷鍖归厤璇锋眰
     */
    private void handleCancelMatchmaking(Long playerId, ChannelHandlerContext ctx) {
        // 鍙栨秷鍖归厤
        if (matchmakingService.cancelMatchmaking(playerId)) {
            sendCancelMatchmakingResponse(ctx, true, "Matchmaking cancelled successfully");
            logger.info("Player {} cancelled matchmaking", playerId);
        } else {
            sendCancelMatchmakingResponse(ctx, false, "Failed to cancel matchmaking");
            logger.warn("Failed to cancel matchmaking for player: {}", playerId);
        }
    }
    
    /**
     * 澶勭悊鑾峰彇鍖归厤鐘舵佽锋眰
     */
    private void handleGetMatchmakingStatus(Long playerId, ChannelHandlerContext ctx) {
        // 鑾峰彇鍖归厤鐘舵
        Map<String, Object> matchStatus = matchmakingService.getMatchmakingStatus(playerId);
        
        // 鍙戦佸尮閰嶇姸鎬佸搷搴
        if (matchStatus != null) {
            sendMatchmakingStatusResponse(ctx, matchStatus, true, "Matchmaking status retrieved");
            logger.info("Retrieved matchmaking status for player: {}", playerId);
        } else {
            sendMatchmakingStatusResponse(ctx, null, false, "Not currently matchmaking");
            logger.info("Player {} is not currently matchmaking", playerId);
        }
    }
    
    private String extractOperation(Object message) {
        // 瀹為檯瀹炵幇涓搴旇ヤ粠娑堟伅瀵硅薄涓瑙ｆ瀽鎿嶄綔绫诲瀷
        // 杩欓噷杩斿洖绀轰緥鍊
        return "startMatchmaking";
    }
    
    private Map<String, Object> extractMatchParams(Object message) {
        // 瀹為檯瀹炵幇涓搴旇ヤ粠娑堟伅瀵硅薄涓瑙ｆ瀽鍖归厤鍙傛暟
        // 杩欓噷杩斿洖绀轰緥鍊
        return Map.of(
            "gameMode", "normal",
            "mapType", "standard",
            "maxPlayers", 10,
            "skillLevel", 50
        );
    }
    
    private void sendStartMatchmakingResponse(ChannelHandlerContext ctx, String matchId, 
                                             boolean success, String message) {
        // 瀹為檯瀹炵幇涓搴旇ユ瀯閫犲苟鍙戦佸紑濮嬪尮閰嶅搷搴旀秷鎭
        logger.info("Sending start matchmaking response: success={}, message={}, matchId={}", 
                   success, message, matchId);
    }
    
    private void sendCancelMatchmakingResponse(ChannelHandlerContext ctx, boolean success, String message) {
        // 瀹為檯瀹炵幇涓搴旇ユ瀯閫犲苟鍙戦佸彇娑堝尮閰嶅搷搴旀秷鎭
        logger.info("Sending cancel matchmaking response: success={}, message={}", success, message);
    }
    
    private void sendMatchmakingStatusResponse(ChannelHandlerContext ctx, Map<String, Object> matchStatus, 
                                             boolean success, String message) {
        // 瀹為檯瀹炵幇涓搴旇ユ瀯閫犲苟鍙戦佸尮閰嶇姸鎬佸搷搴旀秷鎭
        logger.info("Sending matchmaking status response: success={}, message={}", success, message);
        
        // 绀轰緥锛氭墦鍗板尮閰嶇姸鎬佸唴瀹癸紙瀹為檯瀹炵幇涓搴旇ュ皢鐘舵佸簭鍒楀寲涓哄搷搴旀秷鎭锛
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
        // 杩斿洖鍙嶅簭鍒楀寲鍣
        return new ProtobufDeserializer<>(Object.class, MATCHMAKING, bytes -> {
            // 瀹為檯瀹炵幇涓搴旇ユ牴鎹鍏蜂綋鐨勬秷鎭绫诲瀷杩涜屽弽搴忓垪鍖
            // 杩欓噷鍙鏄绀轰緥锛岃繑鍥瀗ull
            return null;
        });
    }
    
    @Override
    public Logger getLogger() {
        return logger;
    }
}