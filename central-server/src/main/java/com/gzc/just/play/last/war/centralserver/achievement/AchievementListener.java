package com.gzc.just.play.last.war.centralserver.achievement;

/**
 * 成就监听器接口
 */
public interface AchievementListener {
    void onAchievementsInitialized(long playerId);

    void onAchievementProgress(long playerId, int achievementId, int progress);

    void onAchievementCompleted(long playerId, int achievementId);

    void onAchievementRewardClaimed(long playerId, int achievementId, int points, int gold);
}
