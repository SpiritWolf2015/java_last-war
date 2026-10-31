package com.gzc.just.play.last.war.centralserver.achievement;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

/**
 * 玩家成就 - 记录玩家的成就进度和完成状态。
 * 既作为 AchievementManager 的领域对象，也作为 Central 侧成就持久化实体。
 */
@Entity(name = "CentralPlayerAchievement")
@Table(name = "player_achievements",
        indexes = {
                @Index(name = "idx_player_achievements_player", columnList = "player_id"),
                @Index(name = "idx_player_achievements_achievement", columnList = "achievement_id")
        })
public class PlayerAchievement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "player_id", nullable = false)
    private long playerId;

    @Column(name = "achievement_id", nullable = false)
    private int achievementId;

    @Column(name = "achievement_name", nullable = false, length = 100)
    private String achievementName = "";

    @Column(name = "progress", nullable = false)
    private int currentProgress;

    @Column(name = "total_progress", nullable = false)
    private int totalProgress = 1;

    @Column(name = "is_completed", nullable = false)
    private boolean completed;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Column(name = "claimed_rewards", nullable = false)
    private boolean claimed;

    @Column(name = "claimed_at")
    private LocalDateTime claimedAt;

    @Transient
    private AchievementConfig config;

    public PlayerAchievement() {
    }

    public PlayerAchievement(long playerId, int achievementId, AchievementConfig config) {
        this.playerId = playerId;
        this.achievementId = achievementId;
        attachConfig(config);
        this.currentProgress = 0;
        this.completed = false;
        this.claimed = false;
    }

    public PlayerAchievement attachConfig(AchievementConfig config) {
        this.config = config;
        if (config != null) {
            this.achievementName = config.getName();
            this.totalProgress = Math.max(1, config.getTargetValue());
        }
        return this;
    }

    public boolean addProgress(int delta) {
        if (completed || delta <= 0) {
            return false;
        }

        currentProgress += delta;
        if (currentProgress >= resolveTargetValue()) {
            complete();
            return true;
        }
        return false;
    }

    public boolean setProgress(int value) {
        if (completed) {
            return false;
        }

        currentProgress = Math.max(value, currentProgress);
        if (currentProgress >= resolveTargetValue()) {
            complete();
            return true;
        }
        return false;
    }

    public boolean claimReward() {
        if (!completed || claimed) {
            return false;
        }

        claimed = true;
        claimedAt = LocalDateTime.now();
        return true;
    }

    public int getProgressPercentage() {
        int targetValue = resolveTargetValue();
        if (targetValue <= 0) {
            return 0;
        }
        return (int) ((long) currentProgress * 100 / targetValue);
    }

    public boolean canClaimReward() {
        return completed && !claimed;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public long getPlayerId() {
        return playerId;
    }

    public void setPlayerId(long playerId) {
        this.playerId = playerId;
    }

    public int getAchievementId() {
        return achievementId;
    }

    public void setAchievementId(int achievementId) {
        this.achievementId = achievementId;
    }

    public AchievementConfig getConfig() {
        return config;
    }

    public void setConfig(AchievementConfig config) {
        attachConfig(config);
    }

    public String getAchievementName() {
        return achievementName;
    }

    public void setAchievementName(String achievementName) {
        this.achievementName = achievementName != null ? achievementName : "";
    }

    public int getCurrentProgress() {
        return currentProgress;
    }

    public void setCurrentProgress(int currentProgress) {
        this.currentProgress = Math.max(0, currentProgress);
    }

    public int getTotalProgress() {
        return totalProgress;
    }

    public void setTotalProgress(int totalProgress) {
        this.totalProgress = Math.max(1, totalProgress);
    }

    public boolean isCompleted() {
        return completed;
    }

    public void setCompleted(boolean completed) {
        this.completed = completed;
        if (!completed) {
            this.completedAt = null;
        }
    }

    public long getCompletionTime() {
        return completedAt != null ? completedAt.toInstant(ZoneOffset.UTC).toEpochMilli() : 0L;
    }

    public void setCompletionTime(long completionTime) {
        this.completedAt = completionTime > 0 ? LocalDateTime.ofEpochSecond(completionTime / 1000, 0, ZoneOffset.UTC) : null;
    }

    public boolean isClaimed() {
        return claimed;
    }

    public void setClaimed(boolean claimed) {
        this.claimed = claimed;
        if (!claimed) {
            this.claimedAt = null;
        }
    }

    public long getClaimTime() {
        return claimedAt != null ? claimedAt.toInstant(ZoneOffset.UTC).toEpochMilli() : 0L;
    }

    public void setClaimTime(long claimTime) {
        this.claimedAt = claimTime > 0 ? LocalDateTime.ofEpochSecond(claimTime / 1000, 0, ZoneOffset.UTC) : null;
    }

    private void complete() {
        if (!completed) {
            completed = true;
            completedAt = LocalDateTime.now();
            currentProgress = resolveTargetValue();
        }
    }

    private int resolveTargetValue() {
        if (config != null && config.getTargetValue() > 0) {
            return config.getTargetValue();
        }
        return Math.max(1, totalProgress);
    }

    @Override
    public String toString() {
        return String.format("PlayerAchievement{playerId=%d, achievementId=%d, progress=%d/%d, completed=%s, claimed=%s}",
                playerId, achievementId, currentProgress, resolveTargetValue(), completed, claimed);
    }
}
