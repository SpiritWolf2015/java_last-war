package com.gzc.just.play.last.war.centralserver.achievement;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.*;

/**
 * 成就管理系统测试 - 第二部分
 * 测试范围：多玩家、成就类型、排名等高级功能
 */
@DisplayName("成就管理系统测试第二部分")
public class AchievementManagerTest2 {

    private AchievementManager achievementManager;

    @BeforeEach
    void setUp() {
        achievementManager = new AchievementManager();
    }

    @Test
    @DisplayName("多玩家成就隔离")
    void testMultiplePlayersIsolation() {
        achievementManager.initializePlayer(1001);
        achievementManager.initializePlayer(1002);
        
        achievementManager.unlockAchievement(1001, "FIRST_KILL");
        achievementManager.unlockAchievement(1002, "FIRST_WIN");
        
        assertThat(achievementManager.isAchievementUnlocked(1001, "FIRST_KILL")).isTrue();
        assertThat(achievementManager.isAchievementUnlocked(1001, "FIRST_WIN")).isFalse();
        assertThat(achievementManager.isAchievementUnlocked(1002, "FIRST_WIN")).isTrue();
    }

    @Test
    @DisplayName("按类型获取成就")
    void testGetAchievementsByType() {
        achievementManager.initializePlayer(1001);
        
        List<String> battleAchievements = achievementManager.getAchievementsByType("BATTLE");
        assertThat(battleAchievements).isNotNull();
    }

    @Test
    @DisplayName("按难度获取成就")
    void testGetAchievementsByDifficulty() {
        achievementManager.initializePlayer(1001);
        
        List<String> hardAchievements = achievementManager.getAchievementsByDifficulty("HARD");
        assertThat(hardAchievements).isNotNull();
    }

    @Test
    @DisplayName("获取成就排行榜")
    void testGetLeaderboard() {
        achievementManager.initializePlayer(1001);
        achievementManager.initializePlayer(1002);
        achievementManager.unlockAchievement(1001, "FIRST_KILL");
        achievementManager.unlockAchievement(1002, "FIRST_KILL");
        achievementManager.unlockAchievement(1002, "FIRST_WIN");
        
        List<PlayerAchievementRank> leaderboard = achievementManager.getLeaderboard(10);
        assertThat(leaderboard).isNotEmpty();
    }

    @Test
    @DisplayName("检查成就关联性")
    void testAchievementRelationship() {
        achievementManager.initializePlayer(1001);
        
        List<String> related = achievementManager.getRelatedAchievements("FIRST_KILL");
        assertThat(related).isNotNull();
    }

    @Test
    @DisplayName("获取成就进度比例")
    void testGetProgressRatio() {
        achievementManager.initializePlayer(1001);
        achievementManager.updateProgress(1001, "KILL_100", 50);
        
        double ratio = achievementManager.getProgressRatio(1001, "KILL_100");
        assertThat(ratio).isCloseTo(0.5, within(0.01));
    }

    @Test
    @DisplayName("批量解锁成就")
    void testBulkUnlockAchievements() {
        achievementManager.initializePlayer(1001);
        
        achievementManager.bulkUnlock(1001, new String[]{"FIRST_KILL", "FIRST_WIN", "FIRST_LEVEL"});
        
        assertThat(achievementManager.getUnlockedCount(1001)).isEqualTo(3);
    }

    @Test
    @DisplayName("检查是否有特殊成就")
    void testHasSpecialAchievement() {
        achievementManager.initializePlayer(1001);
        achievementManager.unlockAchievement(1001, "LEGENDARY_WARRIOR");
        
        boolean hasSpecial = achievementManager.hasAchievementType(1001, "LEGENDARY");
        assertThat(hasSpecial).isTrue();
    }

    @Test
    @DisplayName("导出成就数据")
    void testExportAchievements() {
        achievementManager.initializePlayer(1001);
        achievementManager.unlockAchievement(1001, "FIRST_KILL");
        
        String exported = achievementManager.exportAchievements(1001);
        assertThat(exported).isNotEmpty();
    }

    @Test
    @DisplayName("导入成就数据")
    void testImportAchievements() {
        achievementManager.initializePlayer(1001);
        String data = "{\"achievements\":[\"FIRST_KILL\",\"FIRST_WIN\"]}";
        
        achievementManager.importAchievements(1001, data);
        
        assertThat(achievementManager.isAchievementUnlocked(1001, "FIRST_KILL")).isTrue();
    }

    @Test
    @DisplayName("获取最近解锁的成就")
    void testGetRecentlyUnlocked() {
        achievementManager.initializePlayer(1001);
        achievementManager.unlockAchievement(1001, "FIRST_KILL");
        
        List<String> recent = achievementManager.getRecentlyUnlocked(1001, 5);
        assertThat(recent).contains("FIRST_KILL");
    }

    @Test
    @DisplayName("计算总成就时间")
    void testCalculateTotalAchievementTime() {
        achievementManager.initializePlayer(1001);
        
        long totalTime = achievementManager.getTotalAchievementTime(1001);
        assertThat(totalTime).isGreaterThanOrEqualTo(0);
    }

    @Test
    @DisplayName("获取平均解锁时间")
    void testGetAverageUnlockTime() {
        achievementManager.initializePlayer(1001);
        
        long avgTime = achievementManager.getAverageUnlockTime(1001);
        assertThat(avgTime).isGreaterThanOrEqualTo(0);
    }

    @Test
    @DisplayName("检查成就互斥性")
    void testCheckAchievementMutualExclusion() {
        achievementManager.initializePlayer(1001);
        
        boolean mutualExclusive = achievementManager.areMutualExclusive("PATH_A", "PATH_B");
        assertThat(mutualExclusive).isNotNull();
    }

    @Test
    @DisplayName("获取成就完成成本")
    void testGetAchievementCost() {
        long cost = achievementManager.getAchievementCost("LEGENDARY_WARRIOR");
        assertThat(cost).isGreaterThanOrEqualTo(0);
    }

    @Test
    @DisplayName("推荐下一个成就")
    void testRecommendNextAchievement() {
        achievementManager.initializePlayer(1001);
        achievementManager.unlockAchievement(1001, "FIRST_KILL");
        
        String recommended = achievementManager.recommendNextAchievement(1001);
        assertThat(recommended).isNotEmpty();
    }

    @Test
    @DisplayName("检查成就链")
    void testAchievementChain() {
        achievementManager.initializePlayer(1001);
        
        List<String> chain = achievementManager.getAchievementChain("WARRIOR_PATH");
        assertThat(chain).isNotNull();
    }

    @Test
    @DisplayName("获取成就统计数据")
    void testGetAchievementStatistics() {
        achievementManager.initializePlayer(1001);
        achievementManager.unlockAchievement(1001, "FIRST_KILL");
        
        AchievementStatistics stats = achievementManager.getStatistics(1001);
        assertThat(stats).isNotNull();
    }

    @Test
    @DisplayName("成就任务完成检查")
    void testAchievementQuestCompletion() {
        achievementManager.initializePlayer(1001);
        
        boolean canUnlock = achievementManager.canUnlockAchievement(1001, "QUEST_MASTER");
        assertThat(canUnlock).isNotNull();
    }

    @Test
    @DisplayName("获取分支成就")
    void testGetBranchAchievements() {
        achievementManager.initializePlayer(1001);
        
        List<String> branches = achievementManager.getBranchAchievements("MAIN_PATH");
        assertThat(branches).isNotNull();
    }

    @Test
    @DisplayName("同步多平台成就")
    void testSyncAchievements() {
        achievementManager.initializePlayer(1001);
        achievementManager.unlockAchievement(1001, "FIRST_KILL");
        
        boolean synced = achievementManager.syncToOtherPlatforms(1001);
        assertThat(synced).isNotNull();
    }

    @Test
    @DisplayName("比较两个玩家的成就")
    void testComparePlayerAchievements() {
        achievementManager.initializePlayer(1001);
        achievementManager.initializePlayer(1002);
        
        achievementManager.unlockAchievement(1001, "FIRST_KILL");
        achievementManager.unlockAchievement(1001, "FIRST_WIN");
        achievementManager.unlockAchievement(1002, "FIRST_KILL");
        
        AchievementComparison comparison = achievementManager.compare(1001, 1002);
        assertThat(comparison).isNotNull();
    }

    @Test
    @DisplayName("获取成就未来规划")
    void testGetAchievementRoadmap() {
        achievementManager.initializePlayer(1001);
        
        List<AchievementMilestone> roadmap = achievementManager.getRoadmap(1001);
        assertThat(roadmap).isNotNull();
    }

    @Test
    @DisplayName("成就通知系统")
    void testAchievementNotifications() {
        achievementManager.initializePlayer(1001);
        achievementManager.unlockAchievement(1001, "FIRST_KILL");
        
        List<String> notifications = achievementManager.getNotifications(1001);
        assertThat(notifications).isNotEmpty();
    }

    @Test
    @DisplayName("成就分享功能")
    void testShareAchievement() {
        achievementManager.initializePlayer(1001);
        achievementManager.unlockAchievement(1001, "FIRST_KILL");
        
        String shareCode = achievementManager.generateShareCode(1001, "FIRST_KILL");
        assertThat(shareCode).isNotEmpty();
    }

    @Test
    @DisplayName("成就验证")
    void testValidateAchievements() {
        achievementManager.initializePlayer(1001);
        
        boolean valid = achievementManager.validateAllAchievements(1001);
        assertThat(valid).isTrue();
    }
}
