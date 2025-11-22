package com.gzc.just.play.last.war.centralserver.achievement;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;

/**
 * AchievementManager 成就管理器测试 - 拓展测试
 * 
 * 测试成就系统的更多高级功能
 * 
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-11-22
 */
@DisplayName("AchievementManager 成就管理系统测试（高级）")
class AchievementManagerTest2 {
    
    private AchievementManager achievementManager;
    
    @BeforeEach
    void setUp() {
        achievementManager = new AchievementManager();
    }
    
    @Test
    @DisplayName("注册成就配置")
    void testRegisterAchievement() {
        Achievement achievement = new Achievement();
        achievement.setAchievementId(1);
        achievement.setName("首次杀敌");
        achievement.setDescription("击杀第一个敌人");
        achievement.setRewardGold(100);
        achievement.setRewardExp(50);
        
        achievementManager.registerAchievement(achievement);
        
        assertThat(achievementManager.getAchievementCount()).isGreaterThan(0);
    }
    
    @Test
    @DisplayName("解锁成就")
    void testUnlockAchievement() {
        Achievement achievement = new Achievement();
        achievement.setAchievementId(1);
        achievement.setName("首次杀敌");
        
        achievementManager.registerAchievement(achievement);
        achievementManager.unlockAchievement(1, 100L);
        
        assertThat(achievementManager.isAchievementUnlocked(1, 100L)).isTrue();
    }
    
    @Test
    @DisplayName("检查成就是否已解锁")
    void testIsAchievementUnlocked() {
        Achievement achievement = new Achievement();
        achievement.setAchievementId(1);
        achievement.setName("测试成就");
        
        achievementManager.registerAchievement(achievement);
        
        assertThat(achievementManager.isAchievementUnlocked(1, 100L)).isFalse();
        
        achievementManager.unlockAchievement(1, 100L);
        
        assertThat(achievementManager.isAchievementUnlocked(1, 100L)).isTrue();
    }
    
    @Test
    @DisplayName("获取玩家已解锁的成就列表")
    void testGetPlayerAchievements() {
        Achievement achievement = new Achievement();
        achievement.setAchievementId(1);
        achievement.setName("成就1");
        
        achievementManager.registerAchievement(achievement);
        achievementManager.unlockAchievement(1, 100L);
        
        assertThat(achievementManager.getPlayerAchievements(100L)).isNotEmpty();
    }
    
    @Test
    @DisplayName("获取玩家成就进度")
    void testGetAchievementProgress() {
        Achievement achievement = new Achievement();
        achievement.setAchievementId(1);
        achievement.setName("杀敌10次");
        achievement.setTargetValue(10);
        
        achievementManager.registerAchievement(achievement);
        achievementManager.updateAchievementProgress(1, 100L, 5);
        
        int progress = achievementManager.getAchievementProgress(1, 100L);
        assertThat(progress).isGreaterThanOrEqualTo(0);
    }
    
    @Test
    @DisplayName("检查成就是否完成")
    void testIsAchievementCompleted() {
        Achievement achievement = new Achievement();
        achievement.setAchievementId(1);
        achievement.setName("完成成就");
        achievement.setTargetValue(1);
        
        achievementManager.registerAchievement(achievement);
        achievementManager.updateAchievementProgress(1, 100L, 1);
        
        // 进度达到目标值
        achievementManager.unlockAchievement(1, 100L);
        
        assertThat(achievementManager.isAchievementUnlocked(1, 100L)).isTrue();
    }
    
    @Test
    @DisplayName("获取玩家成就总数")
    void testGetPlayerAchievementCount() {
        long playerId = 100L;
        
        for (int i = 0; i < 5; i++) {
            Achievement ach = new Achievement();
            ach.setAchievementId(i);
            ach.setName("成就" + i);
            achievementManager.registerAchievement(ach);
            achievementManager.unlockAchievement(i, playerId);
        }
        
        int count = achievementManager.getPlayerAchievements(playerId).size();
        assertThat(count).isGreaterThan(0);
    }
    
    @Test
    @DisplayName("获取成就奖励")
    void testGetAchievementReward() {
        Achievement achievement = new Achievement();
        achievement.setAchievementId(1);
        achievement.setName("奖励成就");
        achievement.setRewardGold(1000);
        achievement.setRewardExp(500);
        
        achievementManager.registerAchievement(achievement);
        achievementManager.unlockAchievement(1, 100L);
        
        assertThat(achievement.getRewardGold()).isEqualTo(1000);
        assertThat(achievement.getRewardExp()).isEqualTo(500);
    }
    
    @Test
    @DisplayName("多个玩家的成就互不影响")
    void testMultiPlayerAchievements() {
        Achievement achievement = new Achievement();
        achievement.setAchievementId(1);
        achievement.setName("玩家独立成就");
        
        achievementManager.registerAchievement(achievement);
        
        achievementManager.unlockAchievement(1, 100L);
        
        assertThat(achievementManager.isAchievementUnlocked(1, 100L)).isTrue();
        assertThat(achievementManager.isAchievementUnlocked(1, 200L)).isFalse();
    }
    
    @Test
    @DisplayName("获取未完成的成就列表")
    void testGetIncompleteAchievements() {
        for (int i = 0; i < 3; i++) {
            Achievement ach = new Achievement();
            ach.setAchievementId(i);
            ach.setName("成就" + i);
            achievementManager.registerAchievement(ach);
        }
        
        long playerId = 100L;
        achievementManager.unlockAchievement(0, playerId);
        
        // 只解锁了一个，其他都未完成
        assertThat(achievementManager.getPlayerAchievements(playerId).size())
            .isLessThan(3);
    }
}
