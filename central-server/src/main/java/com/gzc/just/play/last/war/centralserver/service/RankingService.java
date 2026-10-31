package com.gzc.just.play.last.war.centralserver.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 排行榜服务
 * 管理玩家排名与排行榜
 */
@Service("central-rankingService")
public class RankingService {
    private static final Logger LOGGER = LoggerFactory.getLogger(RankingService.class);

    // 玩家排名数据（playerId -> 排名）
    private final Map<Long, Integer> playerRanks = new ConcurrentHashMap<>();

    /**
     * 将玩家加入排名系统
     */
    public void addPlayer(long playerId, String playerName) {
        // 按玩家数量生成排名
        int rank = playerRanks.size() + 1;
        playerRanks.put(playerId, rank);

        LOGGER.info("Player {} added to ranking system with rank {}", playerName, rank);
    }

    /**
     * 查询玩家排名
     */
    public int getPlayerRank(long playerId) {
        return playerRanks.getOrDefault(playerId, 0);
    }

    /**
     * 查询排名靠前的玩家
     */
    public List<Map.Entry<Long, Integer>> getTopPlayers(int count) {
        return playerRanks.entrySet().stream()
                .sorted(Map.Entry.comparingByValue())
                .limit(count)
                .toList();
    }

    /**
     * 查询玩家排行榜列表
     */
    public List<Map<String, Object>> getRankingList(String type, int limit) {
        return playerRanks.entrySet().stream()
                .sorted(Map.Entry.comparingByValue())
                .limit(limit)
                .map(entry -> {
                    Map<String, Object> playerInfo = new HashMap<>();
                    playerInfo.put("playerId", entry.getKey());
                    playerInfo.put("rank", entry.getValue());
                    playerInfo.put("score", entry.getValue() * 100);
                    playerInfo.put("rankingType", type);
                    return playerInfo;
                })
                .toList();
    }

    /**
     * 按 id 查询玩家排名
     */
    public Map<String, Object> getPlayerRanking(Long playerId, String rankingType) {
        Integer rank = playerRanks.get(playerId);
        Map<String, Object> result = new HashMap<>();
        result.put("playerId", playerId);
        result.put("rankingType", rankingType);
        result.put("rank", rank != null ? rank : -1);
        result.put("score", rank != null ? rank * 100 : 0);
        result.put("isRanked", rank != null);
        return result;
    }

    /**
     * 查询好友排行榜
     */
    public List<Map<String, Object>> getFriendRanking(Long playerId, String type) {
        // 好友列表的简单实现
        // 真实系统中这里会查询社交关系数据
        return playerRanks.entrySet().stream()
                .filter(entry -> isFriend(entry.getKey(), playerId))
                .sorted(Map.Entry.comparingByValue())
                .limit(10)
                .map(entry -> {
                    Map<String, Object> friendInfo = new HashMap<>();
                    friendInfo.put("playerId", entry.getKey());
                    friendInfo.put("rank", entry.getValue());
                    friendInfo.put("score", entry.getValue() * 100);
                    friendInfo.put("isFriend", true);
                    return friendInfo;
                })
                .toList();
    }

    /**
     * 判断两个玩家是否为好友
     */
    private boolean isFriend(Long player1Id, Long player2Id) {
        // 简单实现：真实系统中会校验社交数据
        return Math.abs(player1Id - player2Id) <= 100; // 示例启发式规则
    }
}
