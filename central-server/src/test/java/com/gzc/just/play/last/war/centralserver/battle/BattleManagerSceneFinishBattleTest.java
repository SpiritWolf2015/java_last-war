package com.gzc.just.play.last.war.centralserver.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.centralserver.battle.model.Battle;
import com.gzc.just.play.last.war.centralserver.battle.model.BattleStatus;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;

@DisplayName("BattleManager：Scene FinishBattle 结果消费")
class BattleManagerSceneFinishBattleTest {

    @SuppressWarnings("unchecked")
    private static <T> T getField(Object target, String fieldName) {
        try {
            Field field = target.getClass().getDeclaredField(fieldName);
            field.setAccessible(true);
            return (T) field.get(target);
        } catch (Exception e) {
            throw new RuntimeException("Failed to get field: " + fieldName, e);
        }
    }

    @Test
    @DisplayName("completeBattleFromSceneResult：应标记完成并清理 battle/user 归属")
    void completeBattleFromSceneResultShouldFinishBattleAndCleanupOwnership() {
        BattleManager manager = new BattleManager();

        Battle battle = new Battle();
        battle.setBattleId(9001L);
        battle.setStatus(BattleStatus.STARTED);
        battle.setCreateTime(System.currentTimeMillis() - 10_000L);
        battle.setStartTime(System.currentTimeMillis() - 8_000L);
        battle.addPlayer(101L);
        battle.addPlayer(202L);

        Map<Long, Battle> battleMap = getField(manager, "battleMap");
        Map<Long, Long> userToBattleId = getField(manager, "userToBattleId");
        battleMap.put(9001L, battle);
        userToBattleId.put(101L, 9001L);
        userToBattleId.put(202L, 9001L);

        SSToCS.FinishBattle finishBattle = SSToCS.FinishBattle.newBuilder()
                .setMgsid(SSToCS.MsgID.eMsgToCSFromSS_FinishBattle)
                .setBattleid(9001L)
                .setWinGrpID(2)
                .addBattelUserDataList(SSToCS.FinishBattle.BattleUserData.newBuilder()
                        .setGuid(101L)
                        .setHeroguid(70001L)
                        .setTimeinsecond(8)
                        .setIfEnd(true)
                        .setHeroid(11001)
                        .build())
                .build();

        boolean ok = manager.completeBattleFromSceneResult(finishBattle);

        assertTrue(ok);
        assertEquals(BattleStatus.FINISHED, battle.getStatus());
        assertTrue(battle.getFinishTime() > 0L);
        assertFalse(battleMap.containsKey(9001L), "battleMap 应移除已完成 battle");
        assertFalse(userToBattleId.containsKey(101L), "玩家 101 的 battle 归属应清理");
        assertFalse(userToBattleId.containsKey(202L), "玩家 202 的 battle 归属应清理");
    }
}
