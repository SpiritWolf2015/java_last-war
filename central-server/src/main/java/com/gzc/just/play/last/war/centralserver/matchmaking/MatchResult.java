package com.gzc.just.play.last.war.centralserver.matchmaking;

/**
 * 匹配结果
 */
public class MatchResult {
    public MatchmakingRequest player1;

    public MatchmakingRequest player2;

    public long matchTime;

    public MatchResult(MatchmakingRequest player1, MatchmakingRequest player2) {
        this.player1 = player1;
        this.player2 = player2;
        this.matchTime = System.currentTimeMillis();
    }
}
