package com.gzc.just.play.last.war.centralserver.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 鎺掕屾滄湇鍔
 * 绠＄悊鍚勭被鎺掕屾滄暟鎹
 */
@Service
public class RankingService {
    private static final Logger logger = LoggerFactory.getLogger(RankingService.class);
    
    // 鎺掕屾滅紦瀛橈紙绫诲瀷 -> 鎺掕屾滄暟鎹锛
    private final Map<String, List<PlayerRanking>> rankingCache = new ConcurrentHashMap<>();
    
    // 鐢ㄦ埛鎺掑悕缂撳瓨锛堢敤鎴稩D -> 绫诲瀷 -> 鎺掑悕鏁版嵁锛
    private final Map<Long, Map<String, PlayerRanking>> userRankingCache = new ConcurrentHashMap<>();
    
    @PostConstruct
    public void init() {
        // 鍒濆嬪寲鎺掕屾滄暟鎹
        initRankingData();
        
        logger.info("RankingService initialized with {} ranking types", rankingCache.size());
    }
    
    /**
     * 鍒濆嬪寲鎺掕屾滄暟鎹
     */
    private void initRankingData() {
        // 鍒涘缓涓浜涚ず渚嬬帺瀹舵暟鎹
        List<PlayerRanking> scoreRanking = new ArrayList<>();
        List<PlayerRanking> levelRanking = new ArrayList<>();
        List<PlayerRanking> winRateRanking = new ArrayList<>();
        
        // 娣诲姞绀轰緥鐜╁
        addSamplePlayer(scoreRanking, 1001L, "Alice", 95, 58, 75.5, 1200, 905);
        addSamplePlayer(scoreRanking, 1002L, "Bob", 47, 35, 65.0, 1000, 755);
        addSamplePlayer(scoreRanking, 1003L, "Charlie", 52, 42, 80.0, 1300, 1040);
        addSamplePlayer(scoreRanking, 1004L, "David", 48, 31, 60.0, 950, 712);
        addSamplePlayer(scoreRanking, 1005L, "Eve", 47, 39, 70.0, 1100, 825);
        
        // 澶嶅埗鍒板叾浠栨帓琛屾
        levelRanking.addAll(scoreRanking);
        winRateRanking.addAll(scoreRanking);
        
        // 鏍规嵁涓嶅悓鏍囧噯鎺掑簭
        scoreRanking.sort((a, b) -> Integer.compare(b.getScore(), a.getScore()));
        levelRanking.sort((a, b) -> Integer.compare(b.getLevel(), a.getLevel()));
        winRateRanking.sort((a, b) -> Double.compare(b.getWinRate(), a.getWinRate()));
        
        // 璁剧疆鎺掑悕
        assignRanks(scoreRanking);
        assignRanks(levelRanking);
        assignRanks(winRateRanking);
        
        // 缂撳瓨鎺掕屾
        rankingCache.put("score", scoreRanking);
        rankingCache.put("level", levelRanking);
        rankingCache.put("winRate", winRateRanking);
        
        // 缂撳瓨鐜╁舵帓鍚
        cachePlayerRankings(scoreRanking, "score");
        cachePlayerRankings(levelRanking, "level");
        cachePlayerRankings(winRateRanking, "winRate");
    }
    
    /**
     * 娣诲姞绀轰緥鐜╁
     */
    private void addSamplePlayer(List<PlayerRanking> ranking, Long userId, String name, 
                                int level, int wins, double winRate, int totalBattles, int score) {
        PlayerRanking player = new PlayerRanking(userId, name, level, wins, winRate, totalBattles, score);
        ranking.add(player);
    }
    
    /**
     * 鍒嗛厤鎺掑悕
     */
    private void assignRanks(List<PlayerRanking> ranking) {
        for (int i = 0; i < ranking.size(); i++) {
            ranking.get(i).setRank(i + 1);
        }
    }
    
    /**
     * 缂撳瓨鐜╁舵帓鍚
     */
    private void cachePlayerRankings(List<PlayerRanking> ranking, String type) {
        for (PlayerRanking player : ranking) {
            userRankingCache.computeIfAbsent(player.getUserId(), k -> new HashMap<>()).put(type, player);
        }
    }
    
    /**
     * 鐜╁舵帓鍚嶇被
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
     * 鑾峰彇鎺掕屾滃垪琛
     */
    public List<Map<String, Object>> getRankingList(String type, int limit, int offset) {
        List<PlayerRanking> ranking = rankingCache.get(type);
        if (ranking == null) {
            logger.warn("Ranking type not found: {}", type);
            return new ArrayList<>();
        }
        
        // 搴旂敤鍋忕Щ鍜岄檺鍒
        int fromIndex = Math.min(offset, ranking.size());
        int toIndex = Math.min(fromIndex + limit, ranking.size());
        
        List<PlayerRanking> sublist = ranking.subList(fromIndex, toIndex);
        
        // 杞鎹涓篗ap鍒楄〃
        return sublist.stream()
                .map(this::rankingToMap)
                .collect(Collectors.toList());
    }
    
    /**
     * 鑾峰彇鐜╁舵帓鍚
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
     * 鑾峰彇濂藉弸鎺掑悕
     */
    public List<Map<String, Object>> getFriendRanking(Long userId, String type) {
        List<PlayerRanking> ranking = rankingCache.get(type);
        if (ranking == null) {
            return new ArrayList<>();
        }
        
        // 鍦ㄥ疄闄呭疄鐜颁腑锛岃繖閲屽簲璇ユ煡璇㈡暟鎹搴撹幏鍙栧ソ鍙嬪垪琛
        // 杩欓噷浣跨敤绀轰緥濂藉弸鍒楄〃
        Set<Long> friendIds = getSampleFriendIds(userId);
        
        // 杩囨护鍑哄ソ鍙嬬殑鎺掑悕
        return ranking.stream()
                .filter(player -> friendIds.contains(player.getUserId()))
                .map(this::rankingToMap)
                .collect(Collectors.toList());
    }
    
    /**
     * 鑾峰彇绀轰緥濂藉弸ID鍒楄〃
     */
    private Set<Long> getSampleFriendIds(Long userId) {
        // 杩斿洖绀轰緥濂藉弸鍒楄〃
        Set<Long> friendIds = new HashSet<>();
        
        // 绀轰緥濂藉弸鍏崇郴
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
     * 灏嗘帓鍚嶅硅薄杞鎹涓篗ap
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
     * 鏇存柊鐜╁舵帓鍚
     */
    public void updatePlayerRanking(Long userId, int newScore, int newLevel, int newWins, int newTotalBattles) {
        // 鍦ㄥ疄闄呭疄鐜颁腑锛岃繖閲屽簲璇ユ洿鏂版暟鎹搴撲腑鐨勭帺瀹舵暟鎹
        // 鐒跺悗閲嶆柊璁＄畻鎺掑悕骞舵洿鏂扮紦瀛
        
        // 杩欓噷鍙鏄绀轰緥锛屼笉杩涜屽疄闄呮洿鏂
        logger.debug("Updating ranking for player: {}", userId);
    }
    
    /**
     * 鑾峰彇鎺掕屾滅被鍨嬪垪琛
     */
    public Set<String> getRankingTypes() {
        return rankingCache.keySet();
    }
    
    /**
     * 鑾峰彇鎺掕屾滄绘暟
     */
    public int getRankingCount(String type) {
        List<PlayerRanking> ranking = rankingCache.get(type);
        return ranking != null ? ranking.size() : 0;
    }
}