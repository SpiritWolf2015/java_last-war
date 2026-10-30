package com.gzc.just.play.last.war.sceneserver.battle.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;

@DisplayName("BattleState：战斗状态转换集成测试")
class BattleStateIntegrationTest {

    @Test
    @DisplayName("BattleSession 应正确维护 battleState 字段，支持完整状态转换")
    void shouldSupportCompleteStateTransition() {
        long battleId = 9601L;
        BattleSession session = new BattleSession(battleId, "integration-test");

        // 验证初始状态：SELECTING_HERO
        assertEquals(BattleState.SELECTING_HERO, session.getBattleState(),
                "初始状态应为 SELECTING_HERO");

        // 验证状态转换：SELECTING_HERO -> SELECTING_RUNE
        session.setBattleState(BattleState.SELECTING_RUNE);
        assertEquals(BattleState.SELECTING_RUNE, session.getBattleState(),
                "状态转换到 SELECTING_RUNE 失败");

        // 验证状态转换：SELECTING_RUNE -> LOADING
        session.setBattleState(BattleState.LOADING);
        assertEquals(BattleState.LOADING, session.getBattleState(),
                "状态转换到 LOADING 失败");

        // 验证状态转换：LOADING -> IN_PROGRESS
        session.setBattleState(BattleState.IN_PROGRESS);
        assertEquals(BattleState.IN_PROGRESS, session.getBattleState(),
                "状态转换到 IN_PROGRESS 失败");

        // 验证状态转换：IN_PROGRESS -> FINISHED
        session.setBattleState(BattleState.FINISHED);
        assertEquals(BattleState.FINISHED, session.getBattleState(),
                "状态转换到 FINISHED 失败");
    }

    @Test
    @DisplayName("BattleSession.startBattle() 应将状态转换为 IN_PROGRESS")
    void startBattleShouldTransitionToInProgress() {
        long battleId = 9602L;
        BattleSession session = new BattleSession(battleId, "startBattle-test");

        // 添加玩家并启动战斗
        session.addPlayer(2001L, "alice");
        session.addPlayer(2002L, "bob");
        session.startBattle();

        // 验证状态已转换为 IN_PROGRESS
        assertEquals(BattleState.IN_PROGRESS, session.getBattleState(),
                "startBattle() 后状态应为 IN_PROGRESS");
    }

    @Test
    @DisplayName("BattleState 枚举值应与 C++ ESSBattleState 完全对应")
    void battleStateEnumValuesShouldAlignWithCpp() {
        // 验证枚举值与 C++ ESSBattleState 完全对应
        assertEquals(0, BattleState.SELECTING_HERO.ordinal(),
                "SELECTING_HERO 应对应 C++ eSSBS_SelectHero=0");
        assertEquals(1, BattleState.SELECTING_RUNE.ordinal(),
                "SELECTING_RUNE 应对应 C++ eSSBS_SelectRune=1");
        assertEquals(2, BattleState.LOADING.ordinal(),
                "LOADING 应对应 C++ eSSBS_Loading=2");
        assertEquals(3, BattleState.IN_PROGRESS.ordinal(),
                "IN_PROGRESS 应对应 C++ eSSBS_Playing=3");
        assertEquals(4, BattleState.FINISHED.ordinal(),
                "FINISHED 应对应 C++ eSSBS_Finished=4");
    }
}
