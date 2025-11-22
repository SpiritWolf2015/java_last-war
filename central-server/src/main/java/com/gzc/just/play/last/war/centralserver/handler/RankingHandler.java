package com.gzc.just.play.last.war.centralserver.handler;

import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.serializer.ProtobufDeserializer;
import com.gzc.just.play.last.war.common.serializer.MessageDeserializer;
import com.gzc.just.play.last.war.centralserver.service.RankingService;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 鎺掕屾滃勭悊鍣
 * 澶勭悊鎺掕屾滅浉鍏崇殑娑堟伅锛屽傝幏鍙栨帓琛屾溿佽幏鍙栦釜浜烘帓鍚嶇瓑
 */
@Component
public class RankingHandler implements SimpleMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(RankingHandler.class);
    
    @Autowired
    private RankingService rankingService;
    
    private static final int RANKING = 3004;
    
    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        // 浠庝笂涓嬫枃涓鑾峰彇鐜╁禝D
        io.netty.util.AttributeKey<Long> playerIdKey = io.netty.util.AttributeKey.valueOf("playerId");
        Long playerId = ctx.channel().attr(playerIdKey).get();
        
        // 浠庢秷鎭涓瑙ｆ瀽鎿嶄綔绫诲瀷
        String operation = extractOperation(message);
        
        switch (operation) {
            case "getRankingList":
                handleGetRankingList(message, ctx);
                break;
            case "getPlayerRanking":
                handleGetPlayerRanking(playerId, message, ctx);
                break;
            case "getFriendRanking":
                handleGetFriendRanking(playerId, message, ctx);
                break;
            default:
                logger.warn("Unknown ranking operation: {}", operation);
                break;
        }
    }
    
    /**
     * 澶勭悊鑾峰彇鎺掕屾滃垪琛ㄨ锋眰
     */
    private void handleGetRankingList(Object message, ChannelHandlerContext ctx) {
        // 浠庢秷鎭涓瑙ｆ瀽鎺掕屾滅被鍨嬪拰鑼冨洿
        String rankingType = extractRankingType(message);
        int limit = extractLimit(message, 50); // 榛樿よ繑鍥炲墠50鍚
        int offset = extractOffset(message, 0); // 榛樿や粠绗0鍚嶅紑濮
        
        // 鑾峰彇鎺掕屾滃垪琛
        List<Map<String, Object>> rankingList = rankingService.getRankingList(rankingType, limit, offset);
        
        // 鍙戦佹帓琛屾滃垪琛ㄥ搷搴
        sendRankingListResponse(ctx, rankingList, rankingType, limit, offset, 
                              true, "Ranking list retrieved successfully");
        
        logger.info("Retrieved {} ranking list for type: {}", rankingList.size(), rankingType);
    }
    
    /**
     * 澶勭悊鑾峰彇鐜╁舵帓鍚嶈锋眰
     */
    private void handleGetPlayerRanking(Long playerId, Object message, ChannelHandlerContext ctx) {
        // 浠庢秷鎭涓瑙ｆ瀽鎺掕屾滅被鍨
        String rankingType = extractRankingType(message);
        
        // 鑾峰彇鐩鏍囩帺瀹禝D锛堝傛灉鏈夛級
        Long targetPlayerId = extractTargetPlayerId(message);
        if (targetPlayerId == null) {
            targetPlayerId = playerId; // 榛樿よ幏鍙栬嚜宸辩殑鎺掑悕
        }
        
        // 鑾峰彇鐜╁舵帓鍚
        Map<String, Object> playerRanking = rankingService.getPlayerRanking(targetPlayerId, rankingType);
        
        // 鍙戦佺帺瀹舵帓鍚嶅搷搴
        if (playerRanking != null) {
            sendPlayerRankingResponse(ctx, playerRanking, rankingType, targetPlayerId, 
                                    true, "Player ranking retrieved successfully");
            logger.info("Retrieved ranking for player: {}", targetPlayerId);
        } else {
            sendPlayerRankingResponse(ctx, null, rankingType, targetPlayerId, 
                                    false, "Player not found in ranking: " + targetPlayerId);
            logger.warn("Player not found in ranking: {}", targetPlayerId);
        }
    }
    
    /**
     * 澶勭悊鑾峰彇濂藉弸鎺掑悕璇锋眰
     */
    private void handleGetFriendRanking(Long playerId, Object message, ChannelHandlerContext ctx) {
        // 浠庢秷鎭涓瑙ｆ瀽鎺掕屾滅被鍨
        String rankingType = extractRankingType(message);
        
        // 鑾峰彇濂藉弸鎺掑悕
        List<Map<String, Object>> friendRanking = rankingService.getFriendRanking(playerId, rankingType);
        
        // 鍙戦佸ソ鍙嬫帓鍚嶅搷搴
        sendFriendRankingResponse(ctx, friendRanking, rankingType, playerId, 
                                true, "Friend ranking retrieved successfully");
        
        logger.info("Retrieved {} friend rankings for player: {}", friendRanking.size(), playerId);
    }
    
    private String extractOperation(Object message) {
        // 瀹為檯瀹炵幇涓搴旇ヤ粠娑堟伅瀵硅薄涓瑙ｆ瀽鎿嶄綔绫诲瀷
        // 杩欓噷杩斿洖绀轰緥鍊
        return "getRankingList";
    }
    
    private String extractRankingType(Object message) {
        // 瀹為檯瀹炵幇涓搴旇ヤ粠娑堟伅瀵硅薄涓瑙ｆ瀽鎺掕屾滅被鍨
        // 杩欓噷杩斿洖绀轰緥鍊
        return "score"; // 绀轰緥锛氬垎鏁版帓琛屾
    }
    
    private int extractLimit(Object message, int defaultValue) {
        // 瀹為檯瀹炵幇涓搴旇ヤ粠娑堟伅瀵硅薄涓瑙ｆ瀽闄愬埗鏁伴噺
        // 杩欓噷杩斿洖绀轰緥鍊
        return defaultValue;
    }
    
    private int extractOffset(Object message, int defaultValue) {
        // 瀹為檯瀹炵幇涓搴旇ヤ粠娑堟伅瀵硅薄涓瑙ｆ瀽鍋忕Щ閲
        // 杩欓噷杩斿洖绀轰緥鍊
        return defaultValue;
    }
    
    private Long extractTargetPlayerId(Object message) {
        // 瀹為檯瀹炵幇涓搴旇ヤ粠娑堟伅瀵硅薄涓瑙ｆ瀽鐩鏍囩帺瀹禝D
        // 杩欓噷杩斿洖null琛ㄧず浣跨敤褰撳墠鐜╁禝D
        return null;
    }
    
    private void sendRankingListResponse(ChannelHandlerContext ctx, List<Map<String, Object>> rankingList, 
                                       String rankingType, int limit, int offset,
                                       boolean success, String message) {
        // 瀹為檯瀹炵幇涓搴旇ユ瀯閫犲苟鍙戦佹帓琛屾滃垪琛ㄥ搷搴旀秷鎭
        logger.info("Sending ranking list response: success={}, message={}, type={}, count={}", 
                   success, message, rankingType, rankingList.size());
        
        // 绀轰緥锛氭墦鍗版帓琛屾滃垪琛ㄥ唴瀹癸紙瀹為檯瀹炵幇涓搴旇ュ皢鍒楄〃搴忓垪鍖栦负鍝嶅簲娑堟伅锛
        if (success && !rankingList.isEmpty()) {
            logger.debug("Ranking list content for type {}:", rankingType);
            for (Map<String, Object> rank : rankingList) {
                logger.debug("Rank: {}, Player: {}, Score: {}", 
                           rank.get("rank"), rank.get("playerName"), rank.get("score"));
            }
        }
    }
    
    private void sendPlayerRankingResponse(ChannelHandlerContext ctx, Map<String, Object> playerRanking, 
                                         String rankingType, Long playerId,
                                         boolean success, String message) {
        // 瀹為檯瀹炵幇涓搴旇ユ瀯閫犲苟鍙戦佺帺瀹舵帓鍚嶅搷搴旀秷鎭
        logger.info("Sending player ranking response: success={}, message={}, type={}, player={}", 
                   success, message, rankingType, playerId);
        
        // 绀轰緥锛氭墦鍗扮帺瀹舵帓鍚嶅唴瀹癸紙瀹為檯瀹炵幇涓搴旇ュ皢鎺掑悕搴忓垪鍖栦负鍝嶅簲娑堟伅锛
        if (success && playerRanking != null) {
            logger.debug("Player ranking content:");
            for (Map.Entry<String, Object> entry : playerRanking.entrySet()) {
                logger.debug("{}: {}", entry.getKey(), entry.getValue());
            }
        }
    }
    
    private void sendFriendRankingResponse(ChannelHandlerContext ctx, List<Map<String, Object>> friendRanking, 
                                         String rankingType, Long playerId,
                                         boolean success, String message) {
        // 瀹為檯瀹炵幇涓搴旇ユ瀯閫犲苟鍙戦佸ソ鍙嬫帓鍚嶅搷搴旀秷鎭
        logger.info("Sending friend ranking response: success={}, message={}, type={}, player={}, count={}", 
                   success, message, rankingType, playerId, friendRanking.size());
        
        // 绀轰緥锛氭墦鍗板ソ鍙嬫帓鍚嶅唴瀹癸紙瀹為檯瀹炵幇涓搴旇ュ皢鍒楄〃搴忓垪鍖栦负鍝嶅簲娑堟伅锛
        if (success && !friendRanking.isEmpty()) {
            logger.debug("Friend ranking content:");
            for (Map<String, Object> rank : friendRanking) {
                logger.debug("Friend: {}, Rank: {}, Score: {}", 
                           rank.get("playerName"), rank.get("rank"), rank.get("score"));
            }
        }
    }

    @Override
    public int getMessageId() {
        return RANKING;
    }
    
    @Override
    public String getName() {
        return "RankingHandler";
    }
    
    @Override
    public MessageDeserializer getDeserializer() {
        // 杩斿洖鍙嶅簭鍒楀寲鍣
        return new ProtobufDeserializer<>(Object.class, RANKING, bytes -> {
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