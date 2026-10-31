package com.gzc.just.play.last.war.centralserver.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.gzc.just.play.last.war.centralserver.battle.model.Battle;
import com.gzc.just.play.last.war.centralserver.quest.QuestManager;
import com.gzc.just.play.last.war.centralserver.service.UserStatusService;
import com.gzc.just.play.last.war.centralserver.user.model.User;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;

@ExtendWith(MockitoExtension.class)
@DisplayName("BattleSettlementService：Central 正式结算")
class BattleSettlementServiceTest {

    @Mock
    private UserStatusService userStatusService;

    @Mock
    private QuestManager questManager;

    @Mock
    private BattleAchievementFacade battleAchievementFacade;

    private static void setField(Object target, String fieldName, Object value) {
        try {
            Field f = target.getClass().getDeclaredField(fieldName);
            f.setAccessible(true);
            f.set(target, value);
        } catch (Exception e) {
            throw new RuntimeException("Failed to set field: " + fieldName, e);
        }
    }

    @Test
    @DisplayName("settleBattle：应按玩家分组累计胜负、战绩、奖励与上层分发")
    void settleBattleShouldApplyBattleStatsRewardsAndDispatch() {
        BattleSettlementService service = new BattleSettlementService();
        setField(service, "userStatusService", userStatusService);
        setField(service, "questManager", questManager);
        setField(service, "battleAchievementFacade", battleAchievementFacade);

        Battle battle = new Battle();
        battle.setBattleId(9001L);
        battle.setStartTime(System.currentTimeMillis() - 12L * 60_000L);
        battle.setFinishTime(System.currentTimeMillis());
        battle.addPlayer(101L, 1);
        battle.addPlayer(202L, 2);

        User winner = new User();
        winner.setUserId(101L);
        winner.setLevel(10);
        winner.setGold(500L);
        winner.setGems(20L);
        winner.setWinCount(3);
        winner.setLoseCount(1);

        User loser = new User();
        loser.setUserId(202L);
        loser.setLevel(8);
        loser.setGold(300L);
        loser.setGems(8L);
        loser.setWinCount(2);
        loser.setLoseCount(4);

        when(userStatusService.getUserInfoObject(101L)).thenReturn(winner);
        when(userStatusService.getUserInfoObject(202L)).thenReturn(loser);

        SSToCS.FinishBattle finishBattle = SSToCS.FinishBattle.newBuilder()
                .setMgsid(SSToCS.MsgID.eMsgToCSFromSS_FinishBattle)
                .setBattleid(9001L)
                .setWinGrpID(1)
                .addBattelUserDataList(SSToCS.FinishBattle.BattleUserData.newBuilder()
                        .setGuid(101L)
                        .setHerokills(5)
                        .setDeadtimes(2)
                        .setAsskillnum(3)
                        .setDestorybuilding(1)
                        .setLasthitnum(4)
                        .setDiamondused(2)
                        .setGoldused(120)
                        .build())
                .addBattelUserDataList(SSToCS.FinishBattle.BattleUserData.newBuilder()
                        .setGuid(202L)
                        .setHerokills(1)
                        .setDeadtimes(5)
                        .setAsskillnum(0)
                        .setDestorybuilding(0)
                        .setLasthitnum(2)
                        .setDiamondused(1)
                        .setGoldused(40)
                        .build())
                .build();

        int settledUsers = service.settleBattle(battle, finishBattle);

        assertEquals(2, settledUsers);

        assertEquals(4, winner.getWinCount());
        assertEquals(1, winner.getLoseCount());
        assertEquals(1, winner.getTotalBattleCount());
        assertEquals(5, winner.getTotalKills());
        assertEquals(2, winner.getTotalDeaths());
        assertEquals(3, winner.getTotalAssists());
        assertEquals(1, winner.getTotalDestroyBuildings());
        assertEquals(4, winner.getTotalLastHits());
        assertEquals(2L, winner.getTotalDiamondUsed());
        assertEquals(120L, winner.getTotalGoldUsed());
        assertEquals(18L, winner.getGems());
        assertEquals(480L, winner.getGold());
        assertEquals(165L, winner.getExp());

        assertEquals(2, loser.getWinCount());
        assertEquals(5, loser.getLoseCount());
        assertEquals(1, loser.getTotalBattleCount());
        assertEquals(1, loser.getTotalKills());
        assertEquals(5, loser.getTotalDeaths());
        assertEquals(0, loser.getTotalAssists());
        assertEquals(0, loser.getTotalDestroyBuildings());
        assertEquals(2, loser.getTotalLastHits());
        assertEquals(1L, loser.getTotalDiamondUsed());
        assertEquals(40L, loser.getTotalGoldUsed());
        assertEquals(7L, loser.getGems());
        assertEquals(290L, loser.getGold());
        assertEquals(110L, loser.getExp());

        verify(questManager, times(1)).updateQuestProgress(101L, BattleQuestTypes.GAME_PLAY, 1);
        verify(questManager, times(1)).updateQuestProgress(101L, BattleQuestTypes.GAME_WIN, 1);
        verify(questManager, times(1)).updateQuestProgress(101L, BattleQuestTypes.KILL_PLAYER, 5);
        verify(questManager, times(1)).updateQuestProgress(101L, BattleQuestTypes.KILL_BUILD, 1);
        verify(questManager, times(1)).updateQuestProgress(202L, BattleQuestTypes.GAME_PLAY, 1);
        verify(questManager, never()).updateQuestProgress(202L, BattleQuestTypes.GAME_WIN, 1);
        verify(questManager, times(1)).updateQuestProgress(202L, BattleQuestTypes.KILL_PLAYER, 1);
        verify(questManager, never()).updateQuestProgress(202L, BattleQuestTypes.KILL_BUILD, 0);

        verify(battleAchievementFacade, times(1)).onBattleSettled(101L, true, 5);
        verify(battleAchievementFacade, times(1)).onBattleSettled(202L, false, 1);
        verify(userStatusService, times(1)).updateUserInfo(winner);
        verify(userStatusService, times(1)).updateUserInfo(loser);
    }
}
