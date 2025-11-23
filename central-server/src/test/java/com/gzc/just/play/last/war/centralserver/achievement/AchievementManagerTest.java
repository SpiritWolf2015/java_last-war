package com.gzc.just.play.last.war.centralserver.achievement;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;

/**
 * 成就管理系统测试 - 第一部分
 * 测试范围：成就初始化、解锁、进度追踪等
 */
@DisplayName("成就管理系统测试第一部分")
public class AchievementManagerTest {

    private AchievementManager achievementManager;
    private long playerId;

    @BeforeEach
    void setUp() {
        achievementManager = new AchievementManager();
        playerId = 1001;
    }

    @Test
    @DisplayName("初始化玩家成就")
    void testInitializePlayerAchievements() {
        achievementManager.initializePlayer(playerId);
        assertThat(achievementManager.hasPlayer(playerId)).isTrue();
    }

    @Test
    @DisplayName("获取玩家成就")
    void testGetPlayerAchievements() {
        achievementManager.initializePlayer(playerId);
        assertThat(achievementManager.getPlayerAchievements(playerId)).isNotNull();
    }

    @Test
    @DisplayName("解锁成就")
    void testUnlockAchievement() {
        achievementManager.initializePlayer(playerId);
        achievementManager.unlockAchievement(playerId, "FIRST_KILL");
        
        boolean unlocked = achievementManager.isAchievementUnlocked(playerId, "FIRST_KILL");
        assertThat(unlocked).isTrue();
    }

    @Test
    @DisplayName("检查成就是否已解锁")
    void testCheckAchievementUnlocked() {
        achievementManager.initializePlayer(playerId);
        achievementManager.unlockAchievement(playerId, "FIRST_WIN");
        
        assertThat(achievementManager.isAchievementUnlocked(playerId, "FIRST_WIN")).isTrue();
    }

    @Test
    @DisplayName("检查成就是否未解锁")
    void testCheckAchievementLocked() {
        achievementManager.initializePlayer(playerId);
        
        assertThat(achievementManager.isAchievementUnlocked(playerId, "LEGENDARY")).isFalse();
    }

    @Test
    @DisplayName("更新成就进度")
    void testUpdateAchievementProgress() {
        achievementManager.initializePlayer(playerId);
        achievementManager.updateProgress(playerId, "KILL_100", 50);
        
        int progress = achievementManager.getProgress(playerId, "KILL_100");
        assertThat(progress).isEqualTo(50);
    }

    @Test
    @DisplayName("递进成就进度")
    void testIncrementProgress() {
        achievementManager.initializePlayer(playerId);
        achievementManager.incrementProgress(playerId, "LEVEL_UP", 1);
        achievementManager.incrementProgress(playerId, "LEVEL_UP", 1);
        
        int progress = achievementManager.getProgress(playerId, "LEVEL_UP");
        assertThat(progress).isEqualTo(2);
    }

    @Test
    @DisplayName("获取解锁的成就数量")
    void testGetUnlockedCount() {
        achievementManager.initializePlayer(playerId);
        achievementManager.unlockAchievement(playerId, "FIRST_KILL");
        achievementManager.unlockAchievement(playerId, "FIRST_WIN");
        
        int count = achievementManager.getUnlockedCount(playerId);
        assertThat(count).isEqualTo(2);
    }

    @Test
    @DisplayName("获取成就完成百分比")
    void testGetCompletionPercentage() {
        achievementManager.initializePlayer(playerId);
        achievementManager.unlockAchievement(playerId, "FIRST_KILL");
        
        double percentage = achievementManager.getCompletionPercentage(playerId);
        assertThat(percentage).isGreaterThan(0);
    }

    @Test
    @DisplayName("检查是否完成所有成就")
    void testIsAllAchievementsUnlocked() {
        achievementManager.initializePlayer(playerId);
        // 假设总共 10 个成就
        for (int i = 0; i < 10; i++) {
            achievementManager.unlockAchievement(playerId, "ACHIEVEMENT_" + i);
        }
        
        boolean allUnlocked = achievementManager.isAllAchievementsUnlocked(playerId);
        assertThat(allUnlocked).isTrue();
    }

    @Test
    @DisplayName("获取待解锁成就列表")
    void testGetLockedAchievements() {
        achievementManager.initializePlayer(playerId);
        assertThat(achievementManager.getLockedAchievements(playerId)).isNotEmpty();
    }

    @Test
    @DisplayName("重置玩家成就")
    void testResetAchievements() {
        achievementManager.initializePlayer(playerId);
        achievementManager.unlockAchievement(playerId, "FIRST_KILL");
        achievementManager.resetAchievements(playerId);
        
        assertThat(achievementManager.getUnlockedCount(playerId)).isEqualTo(0);
    }

    @Test
    @DisplayName("删除玩家成就数据")
    void testRemovePlayer() {
        achievementManager.initializePlayer(playerId);
        achievementManager.removePlayer(playerId);
        
        assertThat(achievementManager.hasPlayer(playerId)).isFalse();
    }

    @Test
    @DisplayName("获取成就奖励")
    void testGetAchievementReward() {
        achievementManager.initializePlayer(playerId);
        int reward = achievementManager.getReward(playerId, "FIRST_KILL");
        
        assertThat(reward).isGreaterThanOrEqualTo(0);
    }

    @Test
    @DisplayName("领取成就奖励")
    void testClaimReward() {
        achievementManager.initializePlayer(playerId);
        achievementManager.unlockAchievement(playerId, "FIRST_KILL");
        
        boolean claimed = achievementManager.claimReward(playerId, "FIRST_KILL");
        assertThat(claimed).isTrue();
    }
}
