package com.gzc.just.play.last.war.sceneserver.battle.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 战斗信息类 - 增强版，包含所有被引用的方法
 *
 * <p>战斗状态现在使用独立的 {@link BattleState} 枚举，与 C++ ESSBattleState 完全对齐。
 */
public class BattleInfo {
    private long battleId;
    /**
     * 默认对齐 C++ eBattleType_Free，避免临时构造的 BattleInfo 出现 null 类型。
     */
    private BattleType battleType = BattleType.FREE;
    private BattleState battleStatus;  // 已更新为 BattleState 枚举（与 C++ ESSBattleState 对齐）

    /**
     * key: userId
     */
    private Map<Long, BattleUserInfo> playerInfos = new ConcurrentHashMap<>();

    private long startTime;
    private long endTime;
    private long heartBeatTime;

    private int maxPlayers;

    private long selectHeroDeadline;
    private long selectRuneDeadline;
    private long loadingDeadline;

    private int mapId;
    private boolean inProgressInitialized;
    private Integer winnerTeamId;

    /**
     * 战斗取消原因（当 battleStatus = FINISHED 且战斗被取消时使用）
     * 原 C++ 中无 CANCELLED 状态，用此字段区分正常结束和取消
     */
    private String cancelReason;

    /**
     * 队伍预设（某些流程会提前下发两队玩家列表）
     */
    private List<Long> team1Players = new ArrayList<>();
    private List<Long> team2Players = new ArrayList<>();

    /**
     * 战斗类型枚举
     * 
     * 对齐 C++ `EBattleType` 枚举（SSBattle.h 第119-126行）
     * 
     * C++ 枚举值映射：
     * - eBattleType_Free = 0：自由战斗
     * - eBattleType_Room = 1：房间战斗
     * - eBattleType_Match = 2：匹配战斗
     * - eBattleType_Guide1 = 3：引导1战斗
     * - eBattleType_Guide2 = 4：引导2战斗
     */
    public enum BattleType {
        FREE(0),     // 自由战斗（对齐 C++ eBattleType_Free）
        ROOM(1),     // 房间战斗（对齐 C++ eBattleType_Room）
        MATCH(2),    // 匹配战斗（对齐 C++ eBattleType_Match）
        GUIDE1(3),   // 引导1战斗（对齐 C++ eBattleType_Guide1）
        GUIDE2(4);   // 引导2战斗（对齐 C++ eBattleType_Guide2）

        /**
         * 从协议枚举转换（CSToSS.CreateBattle.BattleType）
         * 协议枚举值与 C++ 完全一致
         */
        public static BattleType fromProto(int protoValue) {
            for (BattleType type : values()) {
                if (type.code == protoValue) {
                    return type;
                }
            }
            return FREE; // 默认自由战斗
        }

        /**
         * 转换为协议枚举值
         */
        public int toProto() {
            return this.code;
        }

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
            return FREE; // 默认自由战斗
        }

        /**
         * 对齐 C++ ERobotAIType 枚举
         * 根据战斗类型返回对应的 AI 类型
         * 
         * C++ 逻辑（SSHero.cpp ResetAI()）：
         * - Free/Room → eRobotAIType_PvE (1)
         * - Match → eRobotAIType_Match (2)
         * - Guide → eRobotAIType_Guide (0)
         * 
         * @return AI 类型值（0=Guide, 1=PvE, 2=Match）
         */
        public int toRobotAiType() {
            return switch (this) {
                case FREE, ROOM -> 1;  // eRobotAIType_PvE
                case MATCH -> 2;          // eRobotAIType_Match
                case GUIDE1, GUIDE2 -> 0; // eRobotAIType_Guide
            };
        }
    }

    public BattleInfo() {
    }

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

    /**
     * 获取战斗状态（使用 BattleState 枚举，与 C++ ESSBattleState 对齐）
     */
    public BattleState getStatus() {
        return battleStatus;
    }

    /**
     * 设置战斗状态（使用 BattleState 枚举，与 C++ ESSBattleState 对齐）
     */
    public void setStatus(BattleState battleStatus) {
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

    public long getHeartBeatTime() {
        return heartBeatTime;
    }

    public void setHeartBeatTime(long heartBeatTime) {
        this.heartBeatTime = heartBeatTime;
    }

    public int getMaxPlayers() {
        return maxPlayers;
    }

    public void setMaxPlayers(Integer maxPlayers) {
        this.maxPlayers = maxPlayers != null ? maxPlayers : 0;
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

    /**
     * 允许上层用 null 表示“未设置/不启用”。
     */
    public void setLoadingDeadline(Long loadingDeadline) {
        this.loadingDeadline = loadingDeadline != null ? loadingDeadline : 0L;
    }

    public int getMapId() {
        return mapId;
    }

    public void setMapId(Integer mapId) {
        this.mapId = mapId != null ? mapId : 0;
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

    /**
     * 获取战斗取消原因（当 battleStatus = FINISHED 且战斗被取消时使用）
     * 原 C++ 中无 CANCELLED 状态，用此字段区分正常结束和取消
     */
    public String getCancelReason() {
        return cancelReason;
    }

    /**
     * 设置战斗取消原因
     * @param cancelReason 取消原因，null 表示正常结束
     */
    public void setCancelReason(String cancelReason) {
        this.cancelReason = cancelReason;
    }

    /**
     * 判断战斗是否被取消（通过 cancelReason 字段判断）
     * @return true 表示战斗被取消，false 表示正常结束
     */
    public boolean isCancelled() {
        return cancelReason != null && !cancelReason.isEmpty();
    }

    public List<Long> getTeam1Players() {
        return team1Players;
    }

    public void setTeam1Players(List<Long> team1Players) {
        this.team1Players = team1Players != null ? team1Players : new ArrayList<>();
    }

    public List<Long> getTeam2Players() {
        return team2Players;
    }

    public void setTeam2Players(List<Long> team2Players) {
        this.team2Players = team2Players != null ? team2Players : new ArrayList<>();
    }

    /**
     * 是否已满员
     */
    public boolean isFull() {
        return maxPlayers > 0 && playerInfos.size() >= maxPlayers;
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

    public void addBattleUser(BattleUserInfo userInfo) {
        if (userInfo == null) {
            return;
        }
        playerInfos.put(userInfo.getUserId(), userInfo);
    }

    public void removeBattleUser(Long userId) {
        if (userId == null) {
            return;
        }
        playerInfos.remove(userId);
    }

    public long getDuration() {
        if (startTime > 0 && endTime > 0) {
            return endTime - startTime;
        }
        return 0;
    }

    public void setDuration(long duration) {
        if (duration < 0) {
            duration = 0;
        }
        if (startTime > 0) {
            this.endTime = this.startTime + duration;
        }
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
