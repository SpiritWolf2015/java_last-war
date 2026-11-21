package com.gzc.just.play.last.war.centralserver.matchmaking;

/**
 * 匹配器监听器接口
 */
public interface MatchmakerListener {
    void onMatched(MatchResult result);

    void onRequestExpired(MatchmakingRequest request);
}
