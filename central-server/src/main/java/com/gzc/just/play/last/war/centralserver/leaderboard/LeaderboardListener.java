package com.gzc.just.play.last.war.centralserver.leaderboard;

/**
 * 排行榜监听器接口
 */
public interface LeaderboardListener {
    void onPlayerScoreUpdated(long playerId, long newScore);

    void onBattleResultUpdated(long playerId, boolean win, int kills, int deaths, long scoreGain);
}
