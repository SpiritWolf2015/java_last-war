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
 * 匹配服务
 * 管理玩家匹配和游戏创建
 */
@Service
public class MatchmakingService {
    private static final Logger logger = LoggerFactory.getLogger(MatchmakingService.class);
    
    // 匹配请求（玩家ID -> 匹配信息）
    private final Map<Long, MatchInfo> matchRequests = new ConcurrentHashMap<>();
    
    // 匹配池（匹配参数哈希 -> 玩家列表）
    private final Map<String, Queue<Long>> matchPools = new ConcurrentHashMap<>();
    
    // 活跃匹配（匹配ID -> 匹配信息）
    private final Map<String, MatchInfo> activeMatches = new ConcurrentHashMap<>();
    
    // 匹配ID生成器
    private final AtomicLong matchIdGenerator = new AtomicLong(100000);
    
    @PostConstruct
    public void init() {
        logger.info("MatchmakingService initialized");
    }
    
    /**
     * 匹配信息类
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
     * 匹配状态枚举
     */
    public enum MatchStatus {
        SEARCHING,    // 搜索中
        MATCHED,      // 已匹配
        IN_GAME,      // 游戏中
        COMPLETED,    // 已完成
        CANCELLED     // 已取消
    }
    
    /**
     * 开始匹配
     */
    public String startMatchmaking(Long playerId, Map<String, Object> matchParams) {
        // 检查玩家是否已经在匹配中
        if (matchRequests.containsKey(playerId)) {
            logger.warn("Player {} is already in matchmaking", playerId);
            return null;
        }
        
        // 创建匹配信息
        MatchInfo matchInfo = new MatchInfo(playerId, matchParams);
        matchRequests.put(playerId, matchInfo);
        
        // 根据匹配参数生成匹配池键
        String poolKey = generatePoolKey(matchParams);
        
        // 获取或创建匹配池
        Queue<Long> matchPool = matchPools.computeIfAbsent(poolKey, k -> new LinkedList<>());
        
        // 将玩家加入匹配池
        matchPool.offer(playerId);
        
        logger.info("Player {} started matchmaking in pool: {}", playerId, poolKey);
        
        // 尝试立即匹配
        processMatchmaking();
        
        return matchInfo.getMatchId();
    }
    
    /**
     * 取消匹配
     */
    public boolean cancelMatchmaking(Long playerId) {
        MatchInfo matchInfo = matchRequests.remove(playerId);
        if (matchInfo == null) {
            logger.warn("Player {} is not in matchmaking", playerId);
            return false;
        }
        
        // 从匹配池中移除玩家
        String poolKey = generatePoolKey(matchInfo.getMatchParams());
        Queue<Long> matchPool = matchPools.get(poolKey);
        if (matchPool != null) {
            matchPool.remove(playerId);
            
            // 如果匹配池为空，移除匹配池
            if (matchPool.isEmpty()) {
                matchPools.remove(poolKey);
            }
        }
        
        // 更新匹配状态
        matchInfo.setStatus(MatchStatus.CANCELLED);
        
        // 从活跃匹配中移除（如果有）
        activeMatches.remove(matchInfo.getMatchId());
        
        logger.info("Player {} cancelled matchmaking", playerId);
        return true;
    }
    
    /**
     * 获取匹配状态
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
        
        // 获取同一匹配池的玩家数量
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
     * 处理匹配逻辑（定时任务）
     */
    @Scheduled(fixedDelay = 1000) // 每秒执行一次
    public void processMatchmaking() {
        for (Map.Entry<String, Queue<Long>> entry : matchPools.entrySet()) {
            String poolKey = entry.getKey();
            Queue<Long> matchPool = entry.getValue();
            
            // 如果匹配池中的玩家数量足够，进行匹配
            while (matchPool.size() >= getRequiredPlayers(poolKey)) {
                List<Long> matchedPlayers = new ArrayList<>();
                
                // 从匹配池中取出足够的玩家
                for (int i = 0; i < getRequiredPlayers(poolKey); i++) {
                    Long playerId = matchPool.poll();
                    if (playerId != null) {
                        matchedPlayers.add(playerId);
                    }
                }
                
                // 创建匹配
                if (matchedPlayers.size() >= getRequiredPlayers(poolKey)) {
                    createMatch(matchedPlayers, poolKey);
                } else {
                    // 如果玩家数量不够，放回匹配池
                    for (Long playerId : matchedPlayers) {
                        matchPool.offer(playerId);
                    }
                    break;
                }
            }
        }
    }
    
    /**
     * 创建匹配
     */
    private void createMatch(List<Long> players, String poolKey) {
        // 生成匹配ID
        String matchId = "match_" + matchIdGenerator.incrementAndGet();
        
        // 获取第一个玩家的匹配参数作为匹配参数
        Map<String, Object> matchParams = matchRequests.get(players.get(0)).getMatchParams();
        
        // 为每个玩家创建匹配信息
        List<MatchInfo> playerMatches = new ArrayList<>();
        for (Long playerId : players) {
            MatchInfo matchInfo = matchRequests.get(playerId);
            if (matchInfo != null) {
                // 更新匹配状态
                matchInfo.setStatus(MatchStatus.MATCHED);
                
                // 设置匹配ID
                MatchInfo newMatchInfo = new MatchInfo(matchId, playerId, matchParams);
                newMatchInfo.setStatus(MatchStatus.MATCHED);
                
                // 添加匹配玩家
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
        
        // 在实际实现中，这里应该通知游戏服务器创建游戏
        // 这里只是示例，实际应该发送消息到游戏服务器
        // notifyGameServerToCreateGame(matchId, players, matchParams);
    }
    
    /**
     * 生成匹配池键
     */
    private String generatePoolKey(Map<String, Object> matchParams) {
        // 根据匹配参数生成匹配池键
        // 相同参数的玩家会被放入同一个匹配池
        String gameMode = (String) matchParams.getOrDefault("gameMode", "normal");
        String mapType = (String) matchParams.getOrDefault("mapType", "standard");
        int maxPlayers = (int) matchParams.getOrDefault("maxPlayers", 10);
        int skillLevel = (int) matchParams.getOrDefault("skillLevel", 50);
        
        // 将技能水平分组，每10级为一组
        int skillGroup = (skillLevel / 10) * 10;
        
        return gameMode + "_" + mapType + "_" + maxPlayers + "_skill" + skillGroup;
    }
    
    /**
     * 获取所需的玩家数量
     */
    private int getRequiredPlayers(String poolKey) {
        // 从匹配池键中解析所需玩家数量
        String[] parts = poolKey.split("_");
        for (String part : parts) {
            if (part.matches("\\d+")) {
                try {
                    return Integer.parseInt(part);
                } catch (NumberFormatException e) {
                    // 忽略解析错误
                }
            }
        }
        
        // 默认返回10人
        return 10;
    }
    
    /**
     * 获取匹配信息
     */
    public MatchInfo getMatch(String matchId) {
        return activeMatches.get(matchId);
    }
    
    /**
     * 获取匹配请求
     */
    public MatchInfo getMatchRequest(Long playerId) {
        return matchRequests.get(playerId);
    }
    
    /**
     * 获取活跃匹配数量
     */
    public int getActiveMatchCount() {
        return activeMatches.size();
    }
    
    /**
     * 获取匹配中的玩家数量
     */
    public int getMatchmakingPlayerCount() {
        return matchRequests.size();
    }
    
    /**
     * 获取所有匹配池信息
     */
    public Map<String, Integer> getMatchPoolStatus() {
        Map<String, Integer> poolStatus = new HashMap<>();
        
        for (Map.Entry<String, Queue<Long>> entry : matchPools.entrySet()) {
            poolStatus.put(entry.getKey(), entry.getValue().size());
        }
        
        return poolStatus;
    }
}