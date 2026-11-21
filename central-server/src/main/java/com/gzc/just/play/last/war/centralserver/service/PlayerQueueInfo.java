package com.gzc.just.play.last.war.centralserver.service;

import io.netty.channel.ChannelHandlerContext;

/**
 * 玩家队列信息
 */
public class PlayerQueueInfo {
    long playerId;

    int nsid;

    String playerName;

    int level;

    int matchType;

    int grpId;

    int headId;   // 对应 C++ CCSUser::GetHeadID()

    long gold;    // 对应 C++ CCSUser::GetGold()

    int mapId;

    long queueTime;

    boolean matching;

    ChannelHandlerContext gateCtx;

    // Getter 与 Setter
    public long getPlayerId() {
        return playerId;
    }

    public void setPlayerId(long playerId) {
        this.playerId = playerId;
    }

    public int getNsid() {
        return nsid;
    }

    public void setNsid(int nsid) {
        this.nsid = nsid;
    }

    public String getPlayerName() {
        return playerName;
    }

    public void setPlayerName(String playerName) {
        this.playerName = playerName;
    }

    public int getLevel() {
        return level;
    }

    public void setLevel(int level) {
        this.level = level;
    }

    public int getMatchType() {
        return matchType;
    }

    public int getGrpId() {
        return grpId;
    }

    public void setGrpId(int grpId) {
        this.grpId = grpId;
    }

    public int getHeadId() {
        return headId;
    }

    public void setHeadId(int headId) {
        this.headId = headId;
    }

    public long getGold() {
        return gold;
    }

    public void setGold(long gold) {
        this.gold = gold;
    }

    public void setMatchType(int matchType) {
        this.matchType = matchType;
    }

    public int getMapId() {
        return mapId;
    }

    public void setMapId(int mapId) {
        this.mapId = mapId;
    }

    public long getQueueTime() {
        return queueTime;
    }

    public void setQueueTime(long queueTime) {
        this.queueTime = queueTime;
    }

    public boolean isMatching() {
        return matching;
    }

    public void setMatching(boolean matching) {
        this.matching = matching;
    }

    public ChannelHandlerContext getGateCtx() {
        return gateCtx;
    }

    public void setGateCtx(ChannelHandlerContext gateCtx) {
        this.gateCtx = gateCtx;
    }

    public int getLevelGroup() {
        // 每10级为一个组
        return (level / 10) * 10;
    }
}
