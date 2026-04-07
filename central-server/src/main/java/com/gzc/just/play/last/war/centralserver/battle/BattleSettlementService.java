package com.gzc.just.play.last.war.centralserver.battle;

import com.gzc.just.play.last.war.centralserver.battle.model.Battle;
import com.gzc.just.play.last.war.centralserver.service.UserStatusService;
import com.gzc.just.play.last.war.centralserver.user.model.User;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Central 侧战斗结算应用服务：消费 Scene 回传的 FinishBattle 结果快照，
 * 把战绩、资源消耗与基础胜负累计落到 User 主模型，并通过 UserStatusService 走异步持久化。
 */
@Service("central-battleSettlementService")
public class BattleSettlementService {

    private static final Logger logger = LoggerFactory.getLogger(BattleSettlementService.class);

    @Autowired(required = false)
    private UserStatusService userStatusService;

    public int settleBattle(Battle battle, SSToCS.FinishBattle finishBattle) {
        if (battle == null || finishBattle == null || userStatusService == null) {
            return 0;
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
                logger.warn("[BATTLE_SETTLEMENT] User {} not found while settling battle {}", userId, battle.getBattleId());
                continue;
            }

            applyOutcome(user, battle.getPlayerGroup(userId), winGrpId);
            applyAggregates(user, userResult);
            userStatusService.updateUserInfo(user);
            settledUsers++;
        }

        return settledUsers;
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

    private int safeInt(Integer value) {
        return value != null ? value : 0;
    }

    private long safeLong(Long value) {
        return value != null ? value : 0L;
    }
}
