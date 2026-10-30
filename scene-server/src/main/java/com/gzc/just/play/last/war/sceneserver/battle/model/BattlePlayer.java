package com.gzc.just.play.last.war.sceneserver.battle.model;

/**
 * 战斗参与者信息。
 */
public class BattlePlayer {
    private final long playerId;

    private final String playerName;

    private final long joinTime;

    private volatile boolean ready = false;

    public BattlePlayer(long playerId, String playerName) {
        this.playerId = playerId;
        this.playerName = playerName;
        this.joinTime = System.currentTimeMillis();
    }

    public long getPlayerId() {
        return playerId;
    }

    public String getPlayerName() {
        return playerName;
    }

    public long getJoinTime() {
        return joinTime;
    }

    public boolean isReady() {
        return ready;
    }

    public void setReady(boolean ready) {
        this.ready = ready;
    }
}
