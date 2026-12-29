package com.gzc.just.play.last.war.centralserver.battle;

import java.util.List;
import javax.inject.Inject;
import javax.inject.Singleton;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.centralserver.achievement.AchievementConfig;
import com.gzc.just.play.last.war.centralserver.achievement.AchievementManager;
import com.gzc.just.play.last.war.centralserver.achievement.AchievementType;
import com.gzc.just.play.last.war.centralserver.achievement.PlayerAchievement;
import com.gzc.just.play.last.war.centralserver.achievement.repository.PlayerAchievementRepository;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;

/**
 * 为 BattleSettlementService 提供可注入的战斗成就门面。
 * 当前在保留内存态 AchievementManager 的同时，把玩家成就进度同步落到 `player_achievements` 表，
 * 让结算链具备“可恢复、可追踪、可继续扩展奖励领取”的持久化基础。
 */
@Singleton
public class BattleAchievementFacade implements ProcessService {

    /**
     * 由编译期图构造，内存态成就管理器由图注入。
     *
     * @param achievementManager 内存态成就管理器
     */
    @Inject
    public BattleAchievementFacade(AchievementManager achievementManager) {
        this.achievementManager = achievementManager;
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleAchievementFacade.class);

    private final AchievementManager achievementManager;

    private PlayerAchievementRepository playerAchievementRepository;

    /** 由启动壳显式调用。 */
    public void init() {
        registerDefaults();
    }

    public void onBattleSettled(long playerId, boolean winner, int heroKills) {
        if (playerId <= 0) {
            return;
        }

        ensureLoaded(playerId);

        boolean dirty = false;
        if (winner) {
            achievementManager.updateAchievementProgress(playerId, CentralBattleConsts.FIRST_VICTORY_ID, 1);
            achievementManager.updateAchievementProgress(playerId, CentralBattleConsts.TOTAL_VICTORY_ID, 1);
            dirty = true;
        }
        if (heroKills > 0) {
            achievementManager.updateAchievementProgress(playerId, CentralBattleConsts.TOTAL_KILLS_ID, heroKills);
            dirty = true;
        }

        if (dirty) {
            persistPlayerAchievements(playerId);
        }
    }

    AchievementManager getAchievementManager() {
        return achievementManager;
    }

    private void ensureLoaded(long playerId) {
        achievementManager.initializePlayerAchievements(playerId);
        if (playerAchievementRepository == null) {
            return;
        }

        try {
            List<PlayerAchievement> persisted = playerAchievementRepository.findByPlayerId(playerId);
            for (PlayerAchievement stored : persisted) {
                AchievementConfig config = achievementManager.getAchievementConfig(stored.getAchievementId());
                if (config == null) {
                    continue;
                }

                PlayerAchievement memory = achievementManager.getPlayerAchievement(playerId, stored.getAchievementId());
                if (memory == null) {
                    continue;
                }

                memory.attachConfig(config);
                memory.setCurrentProgress(stored.getCurrentProgress());
                memory.setCompleted(stored.isCompleted());
                memory.setCompletionTime(stored.getCompletionTime());
                memory.setClaimed(stored.isClaimed());
                memory.setClaimTime(stored.getClaimTime());
            }
        } catch (Exception e) {
            LOGGER.warn("Failed to load persisted achievements for player {}", playerId, e);
        }
    }

    private void persistPlayerAchievements(long playerId) {
        if (playerAchievementRepository == null) {
            return;
        }

        try {
            for (PlayerAchievement memory : achievementManager.getPlayerAchievements(playerId)) {
                AchievementConfig config = achievementManager.getAchievementConfig(memory.getAchievementId());
                java.util.Optional<PlayerAchievement> existing = playerAchievementRepository
                    .findByPlayerIdAndAchievementId(playerId, memory.getAchievementId());
                PlayerAchievement entity = existing.isPresent()
                    ? existing.get()
                    : new PlayerAchievement(playerId, memory.getAchievementId(), config);

                entity.attachConfig(config);
                if (config != null) {
                    entity.setAchievementName(config.getName());
                    entity.setTotalProgress(config.getTargetValue());
                }
                entity.setCurrentProgress(memory.getCurrentProgress());
                entity.setCompleted(memory.isCompleted());
                entity.setCompletionTime(memory.getCompletionTime());
                entity.setClaimed(memory.isClaimed());
                entity.setClaimTime(memory.getClaimTime());
                playerAchievementRepository.save(entity);
            }
        } catch (Exception e) {
            LOGGER.warn("Failed to persist achievements for player {}", playerId, e);
        }
    }

    private void registerDefaults() {
        registerIfAbsent(new AchievementConfig(
            CentralBattleConsts.FIRST_VICTORY_ID,
            "首次战斗胜利",
            "赢得第一场战斗",
            AchievementType.FIRST_VICTORY,
            1,
            100,
            500,
            false,
            1,
            "first_victory",
            "战斗"));
        registerIfAbsent(new AchievementConfig(
            CentralBattleConsts.TOTAL_VICTORY_ID,
            "常胜将军",
            "累计赢得 10 场战斗",
            AchievementType.BATTLE_VICTORY,
            10,
            300,
            1500,
            false,
            2,
            "battle_victory",
            "战斗"));
        registerIfAbsent(new AchievementConfig(
            CentralBattleConsts.TOTAL_KILLS_ID,
            "百人斩",
            "累计击杀 100 名英雄",
            AchievementType.TOTAL_KILLS,
            100,
            500,
            2500,
            false,
            3,
            "total_kills",
            "战斗"));
        LOGGER.info("BattleAchievementFacade initialized with default battle achievements");
    }

    private void registerIfAbsent(AchievementConfig config) {
        if (achievementManager.getAchievementConfig(config.getAchievementId()) == null) {
            achievementManager.registerAchievement(config);
        }
    }
}
