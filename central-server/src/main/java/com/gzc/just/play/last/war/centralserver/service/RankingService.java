package com.gzc.just.play.last.war.centralserver.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 排行榜服务
 * 管理各类排行榜数据
 */
@Service
public class RankingService {
    private static final Logger logger = LoggerFactory.getLogger(RankingService.class);
    
    // 排行榜缓存（类型 -> 排行榜数据）
    private final Map<String, List<PlayerRanking>> rankingCache = new ConcurrentHashMap<>();
    
    // 用户排名缓存（用户ID -> 类型 -> 排名数据）
    private final Map<Long, Map<String, PlayerRanking>> userRankingCache = new ConcurrentHashMap<>();
    
    @PostConstruct
    public void init() {
        // 初始化排行榜数据
        initRankingData();
        
        logger.info("RankingService initialized with {} ranking types", rankingCache.size());
    }
    
    /**
     * 初始化排行榜数据
     */
    private void initRankingData() {
        // 创建一些示例玩家数据
        List<PlayerRanking> scoreRanking = new ArrayList<>();
        List<PlayerRanking> levelRanking = new ArrayList<>();
        List<PlayerRanking> winRateRanking = new ArrayList<>();
        
        // 添加示例玩家
        addSamplePlayer(scoreRanking, 1001L, "Alice", 95, 58, 75.5, 1200, 905);
        addSamplePlayer(scoreRanking, 1002L, "Bob", 47, 35, 65.0, 1000, 755);
        addSamplePlayer(scoreRanking, 1003L, "Charlie", 52, 42, 80.0, 1300, 1040);
        addSamplePlayer(scoreRanking, 1004L, "David", 48, 31, 60.0, 950, 712);
        addSamplePlayer(scoreRanking, 1005L, "Eve", 47, 39, 70.0, 1100, 825);
        
        // 复制到其他排行榜
        levelRanking.addAll(scoreRanking);
        winRateRanking.addAll(scoreRanking);
        
        // 根据不同标准排序
        scoreRanking.sort((a, b) -> Integer.compare(b.getScore(), a.getScore()));
        levelRanking.sort((a, b) -> Integer.compare(b.getLevel(), a.getLevel()));
        winRateRanking.sort((a, b) -> Double.compare(b.getWinRate(), a.getWinRate()));
        
        // 设置排名
        assignRanks(scoreRanking);
        assignRanks(levelRanking);
        assignRanks(winRateRanking);
        
        // 缓存排行榜
        rankingCache.put("score", scoreRanking);
        rankingCache.put("level", levelRanking);
        rankingCache.put("winRate", winRateRanking);
        
        // 缓存玩家排名
        cachePlayerRankings(scoreRanking, "score");
        cachePlayerRankings(levelRanking, "level");
        cachePlayerRankings(winRateRanking, "winRate");
    }
    
    /**
     * 添加示例玩家
     */
    private void addSamplePlayer(List<PlayerRanking> ranking, Long userId, String name, 
                                int level, int wins, double winRate, int totalBattles, int score) {
        PlayerRanking player = new PlayerRanking(userId, name, level, wins, winRate, totalBattles, score);
        ranking.add(player);
    }
    
    /**
     * 分配排名
     */
    private void assignRanks(List<PlayerRanking> ranking) {
        for (int i = 0; i < ranking.size(); i++) {
            ranking.get(i).setRank(i + 1);
        }
    }
    
    /**
     * 缓存玩家排名
     */
    private void cachePlayerRankings(List<PlayerRanking> ranking, String type) {
        for (PlayerRanking player : ranking) {
            userRankingCache.computeIfAbsent(player.getUserId(), k -> new HashMap<>()).put(type, player);
        }
    }
    
    /**
     * 玩家排名类
     */
    public static class PlayerRanking {
        private final Long userId;
        private final String playerName;
        private final int level;
        private final int wins;
        private final double winRate;
        private final int totalBattles;
        private final int score;
        private int rank;
        
        public PlayerRanking(Long userId, String playerName, int level, int wins, 
                             double winRate, int totalBattles, int score) {
            this.userId = userId;
            this.playerName = playerName;
            this.level = level;
            this.wins = wins;
            this.winRate = winRate;
            this.totalBattles = totalBattles;
            this.score = score;
        }
        
        // Getters
        public Long getUserId() { return userId; }
        public String getPlayerName() { return playerName; }
        public int getLevel() { return level; }
        public int getWins() { return wins; }
        public double getWinRate() { return winRate; }
        public int getTotalBattles() { return totalBattles; }
        public int getScore() { return score; }
        public int getRank() { return rank; }
        
        // Setters
        public void setRank(int rank) { this.rank = rank; }
    }
    
    /**
     * 获取排行榜列表
     */
    public List<Map<String, Object>> getRankingList(String type, int limit, int offset) {
        List<PlayerRanking> ranking = rankingCache.get(type);
        if (ranking == null) {
            logger.warn("Ranking type not found: {}", type);
            return new ArrayList<>();
        }
        
        // 应用偏移和限制
        int fromIndex = Math.min(offset, ranking.size());
        int toIndex = Math.min(fromIndex + limit, ranking.size());
        
        List<PlayerRanking> sublist = ranking.subList(fromIndex, toIndex);
        
        // 转换为Map列表
        return sublist.stream()
                .map(this::rankingToMap)
                .collect(Collectors.toList());
    }
    
    /**
     * 获取玩家排名
     */
    public Map<String, Object> getPlayerRanking(Long userId, String type) {
        Map<String, PlayerRanking> userRankings = userRankingCache.get(userId);
        if (userRankings == null) {
            return null;
        }
        
        PlayerRanking playerRanking = userRankings.get(type);
        if (playerRanking == null) {
            return null;
        }
        
        return rankingToMap(playerRanking);
    }
    
    /**
     * 获取好友排名
     */
    public List<Map<String, Object>> getFriendRanking(Long userId, String type) {
        List<PlayerRanking> ranking = rankingCache.get(type);
        if (ranking == null) {
            return new ArrayList<>();
        }
        
        // 在实际实现中，这里应该查询数据库获取好友列表
        // 这里使用示例好友列表
        Set<Long> friendIds = getSampleFriendIds(userId);
        
        // 过滤出好友的排名
        return ranking.stream()
                .filter(player -> friendIds.contains(player.getUserId()))
                .map(this::rankingToMap)
                .collect(Collectors.toList());
    }
    
    /**
     * 获取示例好友ID列表
     */
    private Set<Long> getSampleFriendIds(Long userId) {
        // 返回示例好友列表
        Set<Long> friendIds = new HashSet<>();
        
        // 示例好友关系
        if (userId.equals(1001L)) {
            friendIds.add(1002L);
            friendIds.add(1003L);
        } else if (userId.equals(1002L)) {
            friendIds.add(1001L);
            friendIds.add(1004L);
        } else if (userId.equals(1003L)) {
            friendIds.add(1001L);
            friendIds.add(1004L);
            friendIds.add(1005L);
        }
        
        return friendIds;
    }
    
    /**
     * 将排名对象转换为Map
     */
    private Map<String, Object> rankingToMap(PlayerRanking playerRanking) {
        Map<String, Object> map = new HashMap<>();
        map.put("userId", playerRanking.getUserId());
        map.put("playerName", playerRanking.getPlayerName());
        map.put("level", playerRanking.getLevel());
        map.put("wins", playerRanking.getWins());
        map.put("winRate", playerRanking.getWinRate());
        map.put("totalBattles", playerRanking.getTotalBattles());
        map.put("score", playerRanking.getScore());
        map.put("rank", playerRanking.getRank());
        
        return map;
    }
    
    /**
     * 更新玩家排名
     */
    public void updatePlayerRanking(Long userId, int newScore, int newLevel, int newWins, int newTotalBattles) {
        // 在实际实现中，这里应该更新数据库中的玩家数据
        // 然后重新计算排名并更新缓存
        
        // 这里只是示例，不进行实际更新
        logger.debug("Updating ranking for player: {}", userId);
    }
    
    /**
     * 获取排行榜类型列表
     */
    public Set<String> getRankingTypes() {
        return rankingCache.keySet();
    }
    
    /**
     * 获取排行榜总数
     */
    public int getRankingCount(String type) {
        List<PlayerRanking> ranking = rankingCache.get(type);
        return ranking != null ? ranking.size() : 0;
    }
}