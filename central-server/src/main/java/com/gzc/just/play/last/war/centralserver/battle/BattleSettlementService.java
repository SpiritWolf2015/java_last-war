package com.gzc.just.play.last.war.centralserver.battle;

import javax.inject.Inject;
import javax.inject.Singleton;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.centralserver.battle.model.Battle;
import com.gzc.just.play.last.war.centralserver.quest.QuestManager;
import com.gzc.just.play.last.war.centralserver.service.UserStatusService;
import com.gzc.just.play.last.war.centralserver.user.BattleType;
import com.gzc.just.play.last.war.centralserver.user.model.User;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;

/**
 * Central 侧战斗结算应用服务：消费 Scene 回传的 FinishBattle 结果快照，
 * 把战绩、资源消耗、基础奖励以及任务/成就分发统一收口到同一条主链。
 */
@Singleton
public class BattleSettlementService implements ProcessService {

    /** 由图构造的默认实例。 */
    @Inject
    public BattleSettlementService() {
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleSettlementService.class);

    private UserStatusService userStatusService;

    private QuestManager questManager;

    private BattleAchievementFacade battleAchievementFacade;

    private BattleRewardProperties battleRewardProperties;

    private GuideBattleSettlementService guideBattleSettlementService;

    /**
     * 由启动壳显式注入全部业务依赖。
     *
     * @param userStatusService 用户状态服务
     * @param questManager 任务管理器
     * @param battleAchievementFacade 战斗成就门面
     * @param battleRewardProperties 战斗奖励配置
     */
    public void configure(UserStatusService userStatusService, QuestManager questManager,
        BattleAchievementFacade battleAchievementFacade, BattleRewardProperties battleRewardProperties) {
        this.userStatusService = userStatusService;
        this.questManager = questManager;
        this.battleAchievementFacade = battleAchievementFacade;
        this.battleRewardProperties = battleRewardProperties;
    }

    /** 注入引导战专属结算（由图初始化后显式调用），既有 configure(...) 签名不变。 */
    public void configureGuideSettlement(GuideBattleSettlementService guideBattleSettlementService) {
        this.guideBattleSettlementService = guideBattleSettlementService;
    }

    public int settleBattle(Battle battle, SSToCS.FinishBattle finishBattle) {
        if (battle == null || finishBattle == null || userStatusService == null) {
            return 0;
        }
        if (BattleType.Guide1 == battle.getBattleType() && guideBattleSettlementService != null) {
            return guideBattleSettlementService.settleGuideBattle(battle, finishBattle);
        }

        int settledUsers = 0;
        int winGrpId = finishBattle.hasWinGrpID() ? finishBattle.getWinGrpID() : 0;
        for (SSToCS.FinishBattle.BattleUserData userResult : finishBattle.getBattelUserDataListList()) {
            if (userResult == null || !userResult.hasGuid() || userResult.getGuid() <= 0) {
                continue;
            }

            long userId = userResult.getGuid();
            User user = userStatusService.getUserInfoObject(userId);
            if (user == null) {
                LOGGER.warn("[BATTLE_SETTLEMENT] User {} not found while settling battle {}", userId,
                    battle.getBattleId());
                continue;
            }

            Integer playerGroupId = battle.getPlayerGroup(userId);
            boolean winner = isWinner(playerGroupId, winGrpId);
            boolean firstVictory = winner && safeInt(user.getWinCount()) <= 0;

            applyOutcome(user, playerGroupId, winGrpId);
            applyAggregates(user, userResult);
            BattleReward reward = calculateBattleReward(user, battle, winner, firstVictory);
            applyReward(user, reward);
            dispatchQuestProgress(userId, winner, userResult);
            dispatchAchievements(userId, winner, Math.max(0, userResult.getHerokills()));
            userStatusService.updateUserInfo(user);
            settledUsers++;

            LOGGER.info(
                "[BATTLE_SETTLEMENT] battleId={}, userId={}, winner={}, expReward={}, goldReward={}, kills={}, destroyBuildings={}",
                battle.getBattleId(),
                userId,
                winner,
                reward.expReward,
                reward.goldReward,
                Math.max(0, userResult.getHerokills()),
                Math.max(0, userResult.getDestorybuilding()));
        }

        return settledUsers;
    }

    private boolean isWinner(Integer playerGroupId, int winGrpId) {
        return playerGroupId != null && playerGroupId > 0 && winGrpId > 0 && playerGroupId == winGrpId;
    }

    private void applyOutcome(User user, Integer playerGroupId, int winGrpId) {
        if (user == null || playerGroupId == null || playerGroupId <= 0 || winGrpId <= 0) {
            return;
        }
        if (playerGroupId == winGrpId) {
            user.setWinCount(safeInt(user.getWinCount()) + 1);
            return;
        }
        user.setLoseCount(safeInt(user.getLoseCount()) + 1);
    }

    private void applyAggregates(User user, SSToCS.FinishBattle.BattleUserData userResult) {
        int heroKills = Math.max(0, userResult.getHerokills());
        int deadTimes = Math.max(0, userResult.getDeadtimes());
        int assistCount = Math.max(0, userResult.getAsskillnum());
        int destroyBuildingCount = Math.max(0, userResult.getDestorybuilding());
        int lastHitCount = Math.max(0, userResult.getLasthitnum());
        long diamondUsed = Math.max(0L, userResult.getDiamondused());
        long goldUsed = Math.max(0L, userResult.getGoldused());

        user.setTotalBattleCount(safeInt(user.getTotalBattleCount()) + 1);
        user.setTotalKills(safeInt(user.getTotalKills()) + heroKills);
        user.setTotalDeaths(safeInt(user.getTotalDeaths()) + deadTimes);
        user.setTotalAssists(safeInt(user.getTotalAssists()) + assistCount);
        user.setTotalDestroyBuildings(safeInt(user.getTotalDestroyBuildings()) + destroyBuildingCount);
        user.setTotalLastHits(safeInt(user.getTotalLastHits()) + lastHitCount);
        user.setTotalDiamondUsed(safeLong(user.getTotalDiamondUsed()) + diamondUsed);
        user.setTotalGoldUsed(safeLong(user.getTotalGoldUsed()) + goldUsed);

        if (diamondUsed > 0) {
            user.setGems(Math.max(0L, safeLong(user.getGems()) - diamondUsed));
        }
        if (goldUsed > 0) {
            user.setGold(Math.max(0L, safeLong(user.getGold()) - goldUsed));
        }
    }

    private BattleReward calculateBattleReward(User user, Battle battle, boolean winner, boolean firstVictory) {
        int battleMinutes = resolveBattleMinutes(battle);
        long expReward = calculateExpReward(user, battleMinutes, winner);
        long goldReward = calculateGoldReward(battleMinutes, winner, firstVictory);
        return new BattleReward(expReward, goldReward);
    }

    private int resolveBattleMinutes(Battle battle) {
        if (battle == null) {
            return 1;
        }
        long durationMs = battle.getDuration();
        if (durationMs <= 0L) {
            return 1;
        }
        return Math.max(1, (int) Math.ceil(durationMs / 60000.0D));
    }

    private long calculateExpReward(User user, int battleMinutes, boolean winner) {
        Exp exp = battleRewardProperties != null ? battleRewardProperties.getExp() : null;
        int timelineBegin = exp != null ? exp.getTimelineBegin() : CentralBattleConsts.EXP_TIMELINE_BEGIN;
        int timelineEnd = exp != null ? exp.getTimelineEnd() : CentralBattleConsts.EXP_TIMELINE_END;
        int timeFixed = exp != null ? exp.getTimeFixed() : CentralBattleConsts.EXP_TIME_FIXED;
        double winLevelPower = exp != null ? exp.getWinLevelPower() : CentralBattleConsts.WIN_EXP_LV_POWER;
        int winTimeCoefficient = exp != null ? exp.getWinTimeCoefficient() : CentralBattleConsts.WIN_EXP_TIME_COEF;
        int winLevelCoefficient = exp != null ? exp.getWinLevelCoefficient() : CentralBattleConsts.WIN_EXP_LV_COEF;
        int winBase = exp != null ? exp.getWinBase() : CentralBattleConsts.WIN_EXP_BASE;
        double loseLevelPower = exp != null ? exp.getLoseLevelPower() : CentralBattleConsts.LOSE_EXP_LV_POWER;
        int loseTimeCoefficient = exp != null ? exp.getLoseTimeCoefficient() : CentralBattleConsts.LOSE_EXP_TIME_COEF;
        int loseLevelCoefficient = exp != null ? exp.getLoseLevelCoefficient() : CentralBattleConsts.LOSE_EXP_LV_COEF;
        int loseBase = exp != null ? exp.getLoseBase() : CentralBattleConsts.LOSE_EXP_BASE;

        int normalizedMinutes = battleMinutes <= timelineBegin ? timelineBegin : Math.min(battleMinutes, timelineEnd);
        double level = Math.max(1, user != null && user.getLevel() != null ? user.getLevel() : 1);
        double expValue;
        if (winner) {
            expValue = winBase
                + winLevelCoefficient * Math.pow(level, winLevelPower)
                + winTimeCoefficient * (normalizedMinutes - timeFixed);
        } else {
            expValue = loseBase
                + loseLevelCoefficient * Math.pow(level, loseLevelPower)
                + loseTimeCoefficient * (normalizedMinutes - timeFixed);
        }
        return Math.max(0L, (long) Math.ceil(expValue));
    }

    private long calculateGoldReward(int battleMinutes, boolean winner, boolean firstVictory) {
        Gold gold = battleRewardProperties != null ? battleRewardProperties.getGold() : null;
        int timelineBegin = gold != null ? gold.getTimelineBegin() : CentralBattleConsts.GOLD_TIMELINE_BEGIN;
        int timelineMid = gold != null ? gold.getTimelineMid() : CentralBattleConsts.GOLD_TIMELINE_MID;
        int timelineEnd = gold != null ? gold.getTimelineEnd() : CentralBattleConsts.GOLD_TIMELINE_END;
        int timeFixed = gold != null ? gold.getTimeFixed() : CentralBattleConsts.GOLD_TIME_FIXED;
        int winTimeCoefficient = gold != null ? gold.getWinTimeCoefficient() : CentralBattleConsts.WIN_GOLD_TIME_COEF;
        int winBase = gold != null ? gold.getWinBase() : CentralBattleConsts.WIN_GOLD_BASE;
        int loseTimeCoefficient = gold != null ? gold.getLoseTimeCoefficient()
            : CentralBattleConsts.LOSE_GOLD_TIME_COEF;
        int loseBase = gold != null ? gold.getLoseBase() : CentralBattleConsts.LOSE_GOLD_BASE;

        if (winner && firstVictory) {
            return calculateFirstVictoryGoldReward(battleMinutes);
        }
        if (battleMinutes <= timelineBegin) {
            return Math.max(0L, (long) (winner ? winTimeCoefficient : loseTimeCoefficient) * battleMinutes);
        }

        int normalizedMinutes = battleMinutes < timelineMid ? timelineMid : Math.min(battleMinutes, timelineEnd);
        double goldValue = winner
            ? winBase - (normalizedMinutes - timeFixed)
            : loseBase + (normalizedMinutes - timeFixed);
        return Math.max(0L, (long) Math.ceil(goldValue));
    }

    private long calculateFirstVictoryGoldReward(int battleMinutes) {
        FirstVictory firstVictory = battleRewardProperties != null
            ? battleRewardProperties.getGold().getFirstVictory()
            : null;
        Gold gold = battleRewardProperties != null ? battleRewardProperties.getGold() : null;
        int timelineBegin = gold != null ? gold.getTimelineBegin() : CentralBattleConsts.GOLD_TIMELINE_BEGIN;
        int timelineMid = gold != null ? gold.getTimelineMid() : CentralBattleConsts.GOLD_TIMELINE_MID;
        int timelineEnd = gold != null ? gold.getTimelineEnd() : CentralBattleConsts.GOLD_TIMELINE_END;
        int timeFixed = gold != null ? gold.getTimeFixed() : CentralBattleConsts.GOLD_TIME_FIXED;
        int timeCoefficientOne =
            firstVictory != null ? firstVictory.getTimeCoefficientOne()
                : CentralBattleConsts.FIRST_WIN_GOLD_TIME_COEF_ONE;
        int base = firstVictory != null ? firstVictory.getBase() : CentralBattleConsts.FIRST_WIN_GOLD_BASE;
        int timeCoefficientTwo =
            firstVictory != null ? firstVictory.getTimeCoefficientTwo()
                : CentralBattleConsts.FIRST_WIN_GOLD_TIME_COEF_TWO;

        if (battleMinutes <= timelineBegin) {
            return Math.max(0L, (long) timeCoefficientOne * battleMinutes);
        }
        int normalizedMinutes = battleMinutes <= timelineMid ? timelineMid : Math.min(battleMinutes, timelineEnd);
        double goldValue = base - (double) timeCoefficientTwo * (normalizedMinutes - timeFixed);
        return Math.max(0L, (long) Math.ceil(goldValue));
    }

    private void applyReward(User user, BattleReward reward) {
        if (user == null || reward == null) {
            return;
        }
        if (reward.expReward > 0) {
            user.addExp(reward.expReward);
        }
        if (reward.goldReward > 0) {
            user.addGold(reward.goldReward);
        }
    }

    private void dispatchQuestProgress(long userId, boolean winner, SSToCS.FinishBattle.BattleUserData userResult) {
        if (questManager == null) {
            return;
        }
        try {
            questManager.updateQuestProgress(userId, BattleQuestTypes.GAME_PLAY, 1);
            if (winner) {
                questManager.updateQuestProgress(userId, BattleQuestTypes.GAME_WIN, 1);
            }
            int heroKills = Math.max(0, userResult.getHerokills());
            if (heroKills > 0) {
                questManager.updateQuestProgress(userId, BattleQuestTypes.KILL_PLAYER, heroKills);
            }
            int destroyBuildings = Math.max(0, userResult.getDestorybuilding());
            if (destroyBuildings > 0) {
                questManager.updateQuestProgress(userId, BattleQuestTypes.KILL_BUILD, destroyBuildings);
            }
        } catch (Exception e) {
            LOGGER.warn("[BATTLE_SETTLEMENT] Failed to dispatch quest progress for user {}", userId, e);
        }
    }

    private void dispatchAchievements(long userId, boolean winner, int heroKills) {
        if (battleAchievementFacade == null) {
            return;
        }
        try {
            battleAchievementFacade.onBattleSettled(userId, winner, Math.max(0, heroKills));
        } catch (Exception e) {
            LOGGER.warn("[BATTLE_SETTLEMENT] Failed to dispatch achievements for user {}", userId, e);
        }
    }

    private int safeInt(Integer value) {
        return value != null ? value : 0;
    }

    private long safeLong(Long value) {
        return value != null ? value : 0L;
    }
}
