package com.gzc.just.play.last.war.sceneserver.battle.model;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 战斗信息类 - 增强版，包含所有被引用的方法
 */
public class BattleInfo {
    private long battleId;
    private BattleType battleType;
    private BattleStatus battleStatus;
    private Map<Long, BattleUserInfo> playerInfos = new ConcurrentHashMap<>();
    private long startTime;
    private long endTime;
    private int maxPlayers;
    private long selectHeroDeadline;
    private long selectRuneDeadline;
    private long loadingDeadline;
    private int mapId;
    private boolean inProgressInitialized;
    private Integer winnerTeamId;
    
    /**
     * 战斗类型枚举
     */
    public enum BattleType {
        PVP(1),    // PVP战斗
        PVE(2),    // PVE战斗
        SOLO(3),   // 单人战斗
        TEAM(4),   // 团队战斗
        ARENA(5),  // 竞技场
        DUNGEON(6) // 副本
        ;
        
        public static final int PVP_CODE = 1;
        public static final int PVE_CODE = 2;
        
        private final int code;
        
        BattleType(int code) {
            this.code = code;
        }
        
        public int getCode() {
            return code;
        }
        
        public static BattleType fromCode(int code) {
            for (BattleType type : values()) {
                if (type.code == code) {
                    return type;
                }
            }
            return PVP;
        }
    }
    
    /**
     * 战斗状态枚举
     */
    public enum BattleStatus {
        WAITING(1),          // 等待中
        SELECTING_HERO(2),   // 选择英雄
        LOADING(3),          // 加载中
        IN_PROGRESS(4),      // 进行中
        FINISHED(5),         // 已结束
        CANCELLED(6)         // 已取消
        ;
        
        private final int code;
        
        BattleStatus(int code) {
            this.code = code;
        }
        
        public int getCode() {
            return code;
        }
        
        public static BattleStatus fromCode(int code) {
            for (BattleStatus status : values()) {
                if (status.code == code) {
                    return status;
                }
            }
            return WAITING;
        }
    }
    
    public BattleInfo() {
    }
    
    // Getters and Setters - 包含所有被引用的方法
    public long getBattleId() {
        return battleId;
    }
    
    public void setBattleId(long battleId) {
        this.battleId = battleId;
    }
    
    public BattleType getBattleType() {
        return battleType;
    }
    
    public void setBattleType(BattleType battleType) {
        this.battleType = battleType;
    }
    
    public BattleStatus getStatus() {
        return battleStatus;
    }
    
    public void setStatus(BattleStatus battleStatus) {
        this.battleStatus = battleStatus;
    }
    
    public Map<Long, BattleUserInfo> getPlayerInfos() {
        return playerInfos;
    }
    
    public void setPlayerInfos(Map<Long, BattleUserInfo> playerInfos) {
        this.playerInfos = playerInfos;
    }
    
    public long getStartTime() {
        return startTime;
    }
    
    public void setStartTime(long startTime) {
        this.startTime = startTime;
    }
    
    public long getEndTime() {
        return endTime;
    }
    
    public void setEndTime(long endTime) {
        this.endTime = endTime;
    }
    
    public int getMaxPlayers() {
        return maxPlayers;
    }
    
    public void setMaxPlayers(int maxPlayers) {
        this.maxPlayers = maxPlayers;
    }
    
    public long getSelectHeroDeadline() {
        return selectHeroDeadline;
    }
    
    public void setSelectHeroDeadline(long selectHeroDeadline) {
        this.selectHeroDeadline = selectHeroDeadline;
    }
    
    public long getSelectRuneDeadline() {
        return selectRuneDeadline;
    }
    
    public void setSelectRuneDeadline(long selectRuneDeadline) {
        this.selectRuneDeadline = selectRuneDeadline;
    }
    
    public long getLoadingDeadline() {
        return loadingDeadline;
    }
    
    public void setLoadingDeadline(long loadingDeadline) {
        this.loadingDeadline = loadingDeadline;
    }
    
    public int getMapId() {
        return mapId;
    }
    
    public void setMapId(int mapId) {
        this.mapId = mapId;
    }
    
    public boolean isInProgressInitialized() {
        return inProgressInitialized;
    }
    
    public void setInProgressInitialized(boolean inProgressInitialized) {
        this.inProgressInitialized = inProgressInitialized;
    }
    
    public Integer getWinnerTeamId() {
        return winnerTeamId;
    }
    
    public void setWinnerTeamId(Integer winnerTeamId) {
        this.winnerTeamId = winnerTeamId;
    }
    
    public long getDuration() {
        if (startTime > 0 && endTime > 0) {
            return endTime - startTime;
        }
        return 0;
    }
    
    public int getPlayerCount() {
        return playerInfos.size();
    }
    
    public Map<Long, BattleUserInfo> getBattleUsers() {
        return playerInfos;
    }
    
    public BattleUserInfo getUserBattleInfo(long userId) {
        return playerInfos.get(userId);
    }
    
    public Map<Long, BattleInfo> getAllBattleInfos() {
        // 简化实现
        return new ConcurrentHashMap<>();
    }
    
    public void setStateStartTime(long time) {
        // 设置状态开始时间，这里简化处理
        this.startTime = time;
    }
}