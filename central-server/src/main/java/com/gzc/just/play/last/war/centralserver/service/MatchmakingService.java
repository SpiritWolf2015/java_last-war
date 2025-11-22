package com.gzc.just.play.last.war.centralserver.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 鍖归厤鏈嶅姟
 * 绠＄悊鐜╁跺尮閰嶅拰娓告垙鍒涘缓
 */
@Service
public class MatchmakingService {
    private static final Logger logger = LoggerFactory.getLogger(MatchmakingService.class);
    
    // 鍖归厤璇锋眰锛堢帺瀹禝D -> 鍖归厤淇℃伅锛
    private final Map<Long, MatchInfo> matchRequests = new ConcurrentHashMap<>();
    
    // 鍖归厤姹狅紙鍖归厤鍙傛暟鍝堝笇 -> 鐜╁跺垪琛锛
    private final Map<String, Queue<Long>> matchPools = new ConcurrentHashMap<>();
    
    // 娲昏穬鍖归厤锛堝尮閰岻D -> 鍖归厤淇℃伅锛
    private final Map<String, MatchInfo> activeMatches = new ConcurrentHashMap<>();
    
    // 鍖归厤ID鐢熸垚鍣
    private final AtomicLong matchIdGenerator = new AtomicLong(100000);
    
    @PostConstruct
    public void init() {
        logger.info("MatchmakingService initialized");
    }
    
    /**
     * 鍖归厤淇℃伅绫
     */
    public static class MatchInfo {
        private final String matchId;
        private final Long playerId;
        private final Map<String, Object> matchParams;
        private final long startTime;
        private volatile MatchStatus status = MatchStatus.SEARCHING;
        private final List<Long> matchedPlayers = new ArrayList<>();
        
        public MatchInfo(Long playerId, Map<String, Object> matchParams) {
            this.playerId = playerId;
            this.matchParams = new HashMap<>(matchParams);
            this.startTime = System.currentTimeMillis();
            this.matchId = "match_" + System.currentTimeMillis() + "_" + playerId;
        }
        
        private MatchInfo(String matchId, Long playerId, Map<String, Object> matchParams) {
            this.matchId = matchId;
            this.playerId = playerId;
            this.matchParams = new HashMap<>(matchParams);
            this.startTime = System.currentTimeMillis();
        }
        
        // Getters
        public String getMatchId() { return matchId; }
        public Long getPlayerId() { return playerId; }
        public Map<String, Object> getMatchParams() { return matchParams; }
        public long getStartTime() { return startTime; }
        public MatchStatus getStatus() { return status; }
        public List<Long> getMatchedPlayers() { return matchedPlayers; }
        
        // Setters
        public void setStatus(MatchStatus status) { this.status = status; }
        
        public void addMatchedPlayer(Long playerId) {
            matchedPlayers.add(playerId);
        }
    }
    
    /**
     * 鍖归厤鐘舵佹灇涓
     */
    public enum MatchStatus {
        SEARCHING,    // 鎼滅储涓
        MATCHED,      // 宸插尮閰
        IN_GAME,      // 娓告垙涓
        COMPLETED,    // 宸插畬鎴
        CANCELLED     // 宸插彇娑
    }
    
    /**
     * 寮濮嬪尮閰
     */
    public String startMatchmaking(Long playerId, Map<String, Object> matchParams) {
        // 妫鏌ョ帺瀹舵槸鍚﹀凡缁忓湪鍖归厤涓
        if (matchRequests.containsKey(playerId)) {
            logger.warn("Player {} is already in matchmaking", playerId);
            return null;
        }
        
        // 鍒涘缓鍖归厤淇℃伅
        MatchInfo matchInfo = new MatchInfo(playerId, matchParams);
        matchRequests.put(playerId, matchInfo);
        
        // 鏍规嵁鍖归厤鍙傛暟鐢熸垚鍖归厤姹犻敭
        String poolKey = generatePoolKey(matchParams);
        
        // 鑾峰彇鎴栧垱寤哄尮閰嶆睜
        Queue<Long> matchPool = matchPools.computeIfAbsent(poolKey, k -> new LinkedList<>());
        
        // 灏嗙帺瀹跺姞鍏ュ尮閰嶆睜
        matchPool.offer(playerId);
        
        logger.info("Player {} started matchmaking in pool: {}", playerId, poolKey);
        
        // 灏濊瘯绔嬪嵆鍖归厤
        processMatchmaking();
        
        return matchInfo.getMatchId();
    }
    
    /**
     * 鍙栨秷鍖归厤
     */
    public boolean cancelMatchmaking(Long playerId) {
        MatchInfo matchInfo = matchRequests.remove(playerId);
        if (matchInfo == null) {
            logger.warn("Player {} is not in matchmaking", playerId);
            return false;
        }
        
        // 浠庡尮閰嶆睜涓绉婚櫎鐜╁
        String poolKey = generatePoolKey(matchInfo.getMatchParams());
        Queue<Long> matchPool = matchPools.get(poolKey);
        if (matchPool != null) {
            matchPool.remove(playerId);
            
            // 濡傛灉鍖归厤姹犱负绌猴紝绉婚櫎鍖归厤姹
            if (matchPool.isEmpty()) {
                matchPools.remove(poolKey);
            }
        }
        
        // 鏇存柊鍖归厤鐘舵
        matchInfo.setStatus(MatchStatus.CANCELLED);
        
        // 浠庢椿璺冨尮閰嶄腑绉婚櫎锛堝傛灉鏈夛級
        activeMatches.remove(matchInfo.getMatchId());
        
        logger.info("Player {} cancelled matchmaking", playerId);
        return true;
    }
    
    /**
     * 鑾峰彇鍖归厤鐘舵
     */
    public Map<String, Object> getMatchmakingStatus(Long playerId) {
        MatchInfo matchInfo = matchRequests.get(playerId);
        if (matchInfo == null) {
            return null;
        }
        
        Map<String, Object> status = new HashMap<>();
        status.put("matchId", matchInfo.getMatchId());
        status.put("status", matchInfo.getStatus().name());
        status.put("startTime", matchInfo.getStartTime());
        status.put("elapsedTime", System.currentTimeMillis() - matchInfo.getStartTime());
        status.put("matchParams", matchInfo.getMatchParams());
        status.put("matchedPlayers", matchInfo.getMatchedPlayers());
        
        // 鑾峰彇鍚屼竴鍖归厤姹犵殑鐜╁舵暟閲
        String poolKey = generatePoolKey(matchInfo.getMatchParams());
        Queue<Long> matchPool = matchPools.get(poolKey);
        if (matchPool != null) {
            status.put("poolSize", matchPool.size());
        } else {
            status.put("poolSize", 0);
        }
        
        return status;
    }
    
    /**
     * 澶勭悊鍖归厤閫昏緫锛堝畾鏃朵换鍔★級
     */
    @Scheduled(fixedDelay = 1000) // 姣忕掓墽琛屼竴娆
    public void processMatchmaking() {
        for (Map.Entry<String, Queue<Long>> entry : matchPools.entrySet()) {
            String poolKey = entry.getKey();
            Queue<Long> matchPool = entry.getValue();
            
            // 濡傛灉鍖归厤姹犱腑鐨勭帺瀹舵暟閲忚冻澶燂紝杩涜屽尮閰
            while (matchPool.size() >= getRequiredPlayers(poolKey)) {
                List<Long> matchedPlayers = new ArrayList<>();
                
                // 浠庡尮閰嶆睜涓鍙栧嚭瓒冲熺殑鐜╁
                for (int i = 0; i < getRequiredPlayers(poolKey); i++) {
                    Long playerId = matchPool.poll();
                    if (playerId != null) {
                        matchedPlayers.add(playerId);
                    }
                }
                
                // 鍒涘缓鍖归厤
                if (matchedPlayers.size() >= getRequiredPlayers(poolKey)) {
                    createMatch(matchedPlayers, poolKey);
                } else {
                    // 濡傛灉鐜╁舵暟閲忎笉澶燂紝鏀惧洖鍖归厤姹
                    for (Long playerId : matchedPlayers) {
                        matchPool.offer(playerId);
                    }
                    break;
                }
            }
        }
    }
    
    /**
     * 鍒涘缓鍖归厤
     */
    private void createMatch(List<Long> players, String poolKey) {
        // 鐢熸垚鍖归厤ID
        String matchId = "match_" + matchIdGenerator.incrementAndGet();
        
        // 鑾峰彇绗涓涓鐜╁剁殑鍖归厤鍙傛暟浣滀负鍖归厤鍙傛暟
        Map<String, Object> matchParams = matchRequests.get(players.get(0)).getMatchParams();
        
        // 涓烘瘡涓鐜╁跺垱寤哄尮閰嶄俊鎭
        List<MatchInfo> playerMatches = new ArrayList<>();
        for (Long playerId : players) {
            MatchInfo matchInfo = matchRequests.get(playerId);
            if (matchInfo != null) {
                // 鏇存柊鍖归厤鐘舵
                matchInfo.setStatus(MatchStatus.MATCHED);
                
                // 璁剧疆鍖归厤ID
                MatchInfo newMatchInfo = new MatchInfo(matchId, playerId, matchParams);
                newMatchInfo.setStatus(MatchStatus.MATCHED);
                
                // 娣诲姞鍖归厤鐜╁
                for (Long otherPlayer : players) {
                    if (!otherPlayer.equals(playerId)) {
                        newMatchInfo.addMatchedPlayer(otherPlayer);
                    }
                }
                
                activeMatches.put(matchId, newMatchInfo);
                playerMatches.add(newMatchInfo);
            }
        }
        
        logger.info("Created match {} with {} players: {}", matchId, players.size(), players);
        
        // 鍦ㄥ疄闄呭疄鐜颁腑锛岃繖閲屽簲璇ラ氱煡娓告垙鏈嶅姟鍣ㄥ垱寤烘父鎴
        // 杩欓噷鍙鏄绀轰緥锛屽疄闄呭簲璇ュ彂閫佹秷鎭鍒版父鎴忔湇鍔″櫒
        // notifyGameServerToCreateGame(matchId, players, matchParams);
    }
    
    /**
     * 鐢熸垚鍖归厤姹犻敭
     */
    private String generatePoolKey(Map<String, Object> matchParams) {
        // 鏍规嵁鍖归厤鍙傛暟鐢熸垚鍖归厤姹犻敭
        // 鐩稿悓鍙傛暟鐨勭帺瀹朵細琚鏀惧叆鍚屼竴涓鍖归厤姹
        String gameMode = (String) matchParams.getOrDefault("gameMode", "normal");
        String mapType = (String) matchParams.getOrDefault("mapType", "standard");
        int maxPlayers = (int) matchParams.getOrDefault("maxPlayers", 10);
        int skillLevel = (int) matchParams.getOrDefault("skillLevel", 50);
        
        // 灏嗘妧鑳芥按骞冲垎缁勶紝姣10绾т负涓缁
        int skillGroup = (skillLevel / 10) * 10;
        
        return gameMode + "_" + mapType + "_" + maxPlayers + "_skill" + skillGroup;
    }
    
    /**
     * 鑾峰彇鎵闇鐨勭帺瀹舵暟閲
     */
    private int getRequiredPlayers(String poolKey) {
        // 浠庡尮閰嶆睜閿涓瑙ｆ瀽鎵闇鐜╁舵暟閲
        String[] parts = poolKey.split("_");
        for (String part : parts) {
            if (part.matches("\\d+")) {
                try {
                    return Integer.parseInt(part);
                } catch (NumberFormatException e) {
                    // 蹇界暐瑙ｆ瀽閿欒
                }
            }
        }
        
        // 榛樿よ繑鍥10浜
        return 10;
    }
    
    /**
     * 鑾峰彇鍖归厤淇℃伅
     */
    public MatchInfo getMatch(String matchId) {
        return activeMatches.get(matchId);
    }
    
    /**
     * 鑾峰彇鍖归厤璇锋眰
     */
    public MatchInfo getMatchRequest(Long playerId) {
        return matchRequests.get(playerId);
    }
    
    /**
     * 鑾峰彇娲昏穬鍖归厤鏁伴噺
     */
    public int getActiveMatchCount() {
        return activeMatches.size();
    }
    
    /**
     * 鑾峰彇鍖归厤涓鐨勭帺瀹舵暟閲
     */
    public int getMatchmakingPlayerCount() {
        return matchRequests.size();
    }
    
    /**
     * 鑾峰彇鎵鏈夊尮閰嶆睜淇℃伅
     */
    public Map<String, Integer> getMatchPoolStatus() {
        Map<String, Integer> poolStatus = new HashMap<>();
        
        for (Map.Entry<String, Queue<Long>> entry : matchPools.entrySet()) {
            poolStatus.put(entry.getKey(), entry.getValue().size());
        }
        
        return poolStatus;
    }
}