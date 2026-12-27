package com.gzc.just.play.last.war.centralserver.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.inject.Inject;
import javax.inject.Singleton;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;

/**
 * 排行榜服务
 * 管理玩家排名与排行榜
 */
@Singleton
public class RankingService implements ProcessService {

    /** 由图构造的默认实例。 */
    @Inject
    public RankingService() {
    }
    private static final Logger LOGGER = LoggerFactory.getLogger(RankingService.class);

    // 玩家排名数据（playerId -> 排名），仅由中心服全局 actor 线程读写
    private final Map<Long, Integer> playerRanks = new HashMap<>();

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
        List<Map.Entry<Long, Integer>> sorted = new ArrayList<>(playerRanks.entrySet());
        sorted.sort(new RankEntryComparator());
        List<Map.Entry<Long, Integer>> result = new ArrayList<>();
        for (int i = 0; i < count && i < sorted.size(); i++) {
            result.add(sorted.get(i));
        }
        return result;
    }

    /**
     * 查询玩家排行榜列表
     */
    public List<Map<String, Object>> getRankingList(String type, int limit) {
        List<Map.Entry<Long, Integer>> sorted = new ArrayList<>(playerRanks.entrySet());
        sorted.sort(new RankEntryComparator());
        List<Map<String, Object>> result = new ArrayList<>();
        for (int i = 0; i < limit && i < sorted.size(); i++) {
            Map.Entry<Long, Integer> entry = sorted.get(i);
            Map<String, Object> playerInfo = new HashMap<>();
            playerInfo.put("playerId", entry.getKey());
            playerInfo.put("rank", entry.getValue());
            playerInfo.put("score", entry.getValue() * 100);
            playerInfo.put("rankingType", type);
            result.add(playerInfo);
        }
        return result;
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
        List<Map.Entry<Long, Integer>> filtered = new ArrayList<>();
        for (Map.Entry<Long, Integer> entry : playerRanks.entrySet()) {
            if (isFriend(entry.getKey(), playerId)) {
                filtered.add(entry);
            }
        }
        filtered.sort(new RankEntryComparator());
        List<Map<String, Object>> result = new ArrayList<>();
        for (int i = 0; i < 10 && i < filtered.size(); i++) {
            Map.Entry<Long, Integer> entry = filtered.get(i);
            Map<String, Object> friendInfo = new HashMap<>();
            friendInfo.put("playerId", entry.getKey());
            friendInfo.put("rank", entry.getValue());
            friendInfo.put("score", entry.getValue() * 100);
            friendInfo.put("isFriend", true);
            result.add(friendInfo);
        }
        return result;
    }

    /**
     * 判断两个玩家是否为好友
     */
    private boolean isFriend(Long player1Id, Long player2Id) {
        // 简单实现：真实系统中会校验社交数据
        return Math.abs(player1Id - player2Id) <= 100; // 示例启发式规则
    }
}
