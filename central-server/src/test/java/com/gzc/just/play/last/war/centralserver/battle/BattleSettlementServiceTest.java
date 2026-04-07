package com.gzc.just.play.last.war.centralserver.battle;

import com.gzc.just.play.last.war.centralserver.battle.model.Battle;
import com.gzc.just.play.last.war.centralserver.service.UserStatusService;
import com.gzc.just.play.last.war.centralserver.user.model.User;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("BattleSettlementService：Central 正式结算")
class BattleSettlementServiceTest {

    @Mock
    private UserStatusService userStatusService;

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
    @DisplayName("settleBattle：应按玩家分组累计胜负、战绩与资源消耗")
    void settleBattleShouldApplyBattleStatsAndResourceSpend() {
        BattleSettlementService service = new BattleSettlementService();
        setField(service, "userStatusService", userStatusService);

        Battle battle = new Battle();
        battle.setBattleId(9001L);
        battle.addPlayer(101L, 1);
        battle.addPlayer(202L, 2);

        User winner = new User();
        winner.setUserId(101L);
        winner.setGold(500L);
        winner.setGems(20L);
        winner.setWinCount(3);
        winner.setLoseCount(1);

        User loser = new User();
        loser.setUserId(202L);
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
        assertEquals(380L, winner.getGold());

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
        assertEquals(260L, loser.getGold());

        verify(userStatusService, times(1)).updateUserInfo(winner);
        verify(userStatusService, times(1)).updateUserInfo(loser);
    }
}
