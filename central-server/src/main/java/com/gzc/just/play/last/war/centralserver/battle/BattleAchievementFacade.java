package com.gzc.just.play.last.war.centralserver.battle;

import com.gzc.just.play.last.war.centralserver.achievement.AchievementConfig;
import com.gzc.just.play.last.war.centralserver.achievement.AchievementManager;
import com.gzc.just.play.last.war.centralserver.achievement.AchievementType;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 为 BattleSettlementService 提供最小可注入的成就兼容层。
 * 当前先以内存态 AchievementManager 承接战斗胜利/累计击杀两类语义，
 * 后续如需持久化可在此 facade 外侧继续扩展仓储与同步链路。
 */
@Service("central-battleAchievementFacade")
public class BattleAchievementFacade {

    private static final Logger logger = LoggerFactory.getLogger(BattleAchievementFacade.class);

    static final int FIRST_VICTORY_ID = 10001;
    static final int TOTAL_VICTORY_ID = 10002;
    static final int TOTAL_KILLS_ID = 10003;

    private final AchievementManager achievementManager = new AchievementManager();

    @PostConstruct
    public void init() {
        registerDefaults();
    }

    public void onBattleSettled(long playerId, boolean winner, int heroKills) {
        if (playerId <= 0) {
            return;
        }
        achievementManager.initializePlayerAchievements(playerId);
        if (winner) {
            achievementManager.updateAchievementProgress(playerId, FIRST_VICTORY_ID, 1);
            achievementManager.updateAchievementProgress(playerId, TOTAL_VICTORY_ID, 1);
        }
        if (heroKills > 0) {
            achievementManager.updateAchievementProgress(playerId, TOTAL_KILLS_ID, heroKills);
        }
    }

    AchievementManager getAchievementManager() {
        return achievementManager;
    }

    private void registerDefaults() {
        registerIfAbsent(new AchievementConfig(
                FIRST_VICTORY_ID,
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
                TOTAL_VICTORY_ID,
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
                TOTAL_KILLS_ID,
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
        logger.info("BattleAchievementFacade initialized with default battle achievements");
    }

    private void registerIfAbsent(AchievementConfig config) {
        if (achievementManager.getAchievementConfig(config.getAchievementId()) == null) {
            achievementManager.registerAchievement(config);
        }
    }
}
