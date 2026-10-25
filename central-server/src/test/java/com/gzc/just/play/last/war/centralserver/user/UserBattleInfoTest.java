package com.gzc.just.play.last.war.centralserver.user;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 移植 C++ `CCSUserBattleInfo` 的回归测试。
 */
@DisplayName("玩家战斗信息 CCSUserBattleInfo")
class UserBattleInfoTest {

    @Test
    @DisplayName("初始为 Free/Free，battleId 与 battleGrpId 为 0")
    void initialState() {
        UserBattleInfo info = new UserBattleInfo();
        assertEquals(BattleType.Free, info.getBattleType());
        assertEquals(BattleState.Free, info.getBattleState());
        assertEquals(0L, info.getBattleId());
        assertEquals(0L, info.getBattleGrpId());
    }

    @Test
    @DisplayName("changeTypeWithState 同时改类型与状态")
    void changeTypeWithState() {
        UserBattleInfo info = new UserBattleInfo();
        info.changeTypeWithState(BattleType.Match, BattleState.Wait);
        assertEquals(BattleType.Match, info.getBattleType());
        assertEquals(BattleState.Wait, info.getBattleState());
    }

    @Test
    @DisplayName("changeTypeWithState 状态默认 Free")
    void changeTypeWithStateDefaultsToFreeState() {
        UserBattleInfo info = new UserBattleInfo();
        info.changeTypeWithState(BattleType.Room);
        assertEquals(BattleType.Room, info.getBattleType());
        assertEquals(BattleState.Free, info.getBattleState());
    }

    @Test
    @DisplayName("changeState / changeBattleId / changeBattleGrp 单独生效")
    void changeStateAndIds() {
        UserBattleInfo info = new UserBattleInfo();
        info.changeTypeWithState(BattleType.Match, BattleState.Wait);
        info.changeState(BattleState.Async);
        assertEquals(BattleState.Async, info.getBattleState());
        assertSame(BattleType.Match, info.getBattleType(), "changeState 不应改动 type");

        info.changeBattleId(123456789L);
        assertEquals(123456789L, info.getBattleId());
        info.changeBattleGrp(2L);
        assertEquals(2L, info.getBattleGrpId());
    }

    @Test
    @DisplayName("changeTypeWithState(Free) 抛 IllegalStateException 且不改状态")
    void changeTypeWithStateFreeThrows() {
        UserBattleInfo info = new UserBattleInfo();
        info.changeTypeWithState(BattleType.Match, BattleState.Wait);

        assertThrows(IllegalStateException.class, () -> info.changeTypeWithState(BattleType.Free));
        assertEquals(BattleType.Match, info.getBattleType());
        assertEquals(BattleState.Wait, info.getBattleState());
    }

    @Test
    @DisplayName("clear(reason) 重置为 Free/Free 并清 battleId / battleGrpId")
    void clearResetsEverything() {
        UserBattleInfo info = new UserBattleInfo();
        info.changeTypeWithState(BattleType.Match, BattleState.Wait);
        info.changeBattleId(99L);
        info.changeBattleGrp(3L);

        info.clear(11);

        assertEquals(BattleType.Free, info.getBattleType());
        assertEquals(BattleState.Free, info.getBattleState());
        assertEquals(0L, info.getBattleId());
        assertEquals(0L, info.getBattleGrpId());
    }
}
