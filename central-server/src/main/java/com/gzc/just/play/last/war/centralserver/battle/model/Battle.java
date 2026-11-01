package com.gzc.just.play.last.war.centralserver.battle.model;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import com.gzc.just.play.last.war.centralserver.user.BattleType;

public class Battle {
    private long battleId;

    private long creatorId;

    private String battleName;

    private int mapId;

    private int maxPlayers;

    private BattleStatus status;

    private Set<Long> players;

    private Map<Long, Integer> playerGroupIds;

    private long createTime;

    private long startTime;

    private long finishTime;

    private BattleResult result;

    /**
     * 承接本场战斗的 SceneServer ID（对齐 C++ CCSBattle::GetSSID()）。
     *
     * null 表示尚未登记：对账清理时 SHALL 跳过该战斗。
     */
    private Integer ssId;

    /**
     * 战斗类型（对齐 C++ {@code CCSBattle::m_Type}，{@code CSBattle.h:31}）。
     *
     * null 表示未登记：孤儿清除时 SHALL 跳过玩家状态回收。
     */
    private BattleType battleType;

    /**
     * 进入「异步中」的时刻（毫秒）；null 表示不在异步态。
     *
     * 供 Async 超时兜底使用：超过阈值仍停留则回滚玩家并清理战斗（C++ 侧无此兜底，属刻意补齐）。
     */
    private Long asyncSinceMillis;

    public Battle() {
        this.players = new HashSet<>();
        this.playerGroupIds = new HashMap<>();
        this.status = BattleStatus.WAITING;
    }

    // Getter 与 Setter
    /**
     * 承接本场战斗的 SceneServer ID。
     *
     * @return 已登记的 ssid；未登记返回 null
     */
    /**
     * 取战斗类型。
     *
     * @return 战斗类型；未登记返回 null
     */
    public BattleType getBattleType() {
        return battleType;
    }

    /**
     * 设置战斗类型。
     *
     * @param battleType 战斗类型，可为 null 表示未登记
     */
    /**
     * 取进入「异步中」的时刻。
     *
     * @return 时刻毫秒；不在异步态返回 null
     */
    public Long getAsyncSinceMillis() {
        return asyncSinceMillis;
    }

    /**
     * 设置进入「异步中」的时刻。
     *
     * @param asyncSinceMillis 时刻毫秒，可为 null 表示不在异步态
     */
    public void setAsyncSinceMillis(Long asyncSinceMillis) {
        this.asyncSinceMillis = asyncSinceMillis;
    }

    public void setBattleType(BattleType battleType) {
        this.battleType = battleType;
    }

    public Integer getSsId() {
        return ssId;
    }

    /**
     * 设置承接本场战斗的 SceneServer ID。
     *
     * @param ssId 目标 SceneServer 的 ssid，可为 null 表示未登记
     */
    public void setSsId(Integer ssId) {
        this.ssId = ssId;
    }

    public long getBattleId() {
        return battleId;
    }

    public void setBattleId(long battleId) {
        this.battleId = battleId;
    }

    public long getCreatorId() {
        return creatorId;
    }

    public void setCreatorId(long creatorId) {
        this.creatorId = creatorId;
    }

    public String getBattleName() {
        return battleName;
    }

    public void setBattleName(String battleName) {
        this.battleName = battleName;
    }

    public int getMapId() {
        return mapId;
    }

    public void setMapId(int mapId) {
        this.mapId = mapId;
    }

    public int getMaxPlayers() {
        return maxPlayers;
    }

    public void setMaxPlayers(int maxPlayers) {
        this.maxPlayers = maxPlayers;
    }

    public BattleStatus getStatus() {
        return status;
    }

    public void setStatus(BattleStatus status) {
        this.status = status;
    }

    public Set<Long> getPlayers() {
        return new HashSet<>(players);
    }

    public void setPlayers(Set<Long> players) {
        this.players = new HashSet<>(players);
        if (this.playerGroupIds != null) {
            this.playerGroupIds.keySet().retainAll(this.players);
        }
    }

    public Map<Long, Integer> getPlayerGroupIds() {
        return new HashMap<>(playerGroupIds);
    }

    public void setPlayerGroupIds(Map<Long, Integer> playerGroupIds) {
        this.playerGroupIds = playerGroupIds == null ? new HashMap<>() : new HashMap<>(playerGroupIds);
        if (players != null && !players.isEmpty()) {
            this.playerGroupIds.keySet().retainAll(players);
        }
    }

    public long getCreateTime() {
        return createTime;
    }

    public void setCreateTime(long createTime) {
        this.createTime = createTime;
    }

    public long getStartTime() {
        return startTime;
    }

    public void setStartTime(long startTime) {
        this.startTime = startTime;
    }

    public long getFinishTime() {
        return finishTime;
    }

    public void setFinishTime(long finishTime) {
        this.finishTime = finishTime;
    }

    public BattleResult getResult() {
        return result;
    }

    public void setResult(BattleResult result) {
        this.result = result;
    }

    public boolean addPlayer(long userId) {
        return addPlayer(userId, 0);
    }

    public boolean addPlayer(long userId, int groupId) {
        boolean added = players.add(userId);
        if (groupId > 0) {
            playerGroupIds.put(userId, groupId);
        }
        return added;
    }

    public Integer getPlayerGroup(long userId) {
        return playerGroupIds.get(userId);
    }

    public boolean removePlayer(long userId) {
        playerGroupIds.remove(userId);
        return players.remove(userId);
    }

    public boolean hasPlayer(long userId) {
        return players.contains(userId);
    }

    public boolean isFull() {
        return players.size() >= maxPlayers;
    }

    public int getPlayerCount() {
        return players.size();
    }

    public int getRemainingSlots() {
        return maxPlayers - players.size();
    }

    public long getDuration() {
        if (startTime <= 0) {
            return 0;
        }
        long endTime = finishTime > 0 ? finishTime : System.currentTimeMillis();
        return endTime - startTime;
    }

    @Override
    public String toString() {
        return "Battle{" +
            "battleId=" + battleId +
            ", creatorId=" + creatorId +
            ", battleName='" + battleName + '\'' +
            ", mapId=" + mapId +
            ", maxPlayers=" + maxPlayers +
            ", status=" + status +
            ", players=" + players.size() + "/" + maxPlayers +
            ", result=" + result +
            '}';
    }

    // 内部类 BattleResult
    public static class BattleResult {
        private long winnerId;

        private int winnerScore;

        private int loserScore;

        private long battleDuration;

        public BattleResult() {
        }

        public BattleResult(long winnerId, int winnerScore, int loserScore, long battleDuration) {
            this.winnerId = winnerId;
            this.winnerScore = winnerScore;
            this.loserScore = loserScore;
            this.battleDuration = battleDuration;
        }

        public long getWinnerId() {
            return winnerId;
        }

        public void setWinnerId(long winnerId) {
            this.winnerId = winnerId;
        }

        public int getWinnerScore() {
            return winnerScore;
        }

        public void setWinnerScore(int winnerScore) {
            this.winnerScore = winnerScore;
        }

        public int getLoserScore() {
            return loserScore;
        }

        public void setLoserScore(int loserScore) {
            this.loserScore = loserScore;
        }

        public long getBattleDuration() {
            return battleDuration;
        }

        public void setBattleDuration(long battleDuration) {
            this.battleDuration = battleDuration;
        }

        @Override
        public String toString() {
            return "BattleResult{" +
                "winnerId=" + winnerId +
                ", winnerScore=" + winnerScore +
                ", loserScore=" + loserScore +
                ", battleDuration=" + battleDuration +
                '}';
        }
    }
}
