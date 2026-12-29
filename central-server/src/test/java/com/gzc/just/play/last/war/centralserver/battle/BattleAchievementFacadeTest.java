package com.gzc.just.play.last.war.centralserver.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.centralserver.achievement.AchievementManager;
import com.gzc.just.play.last.war.centralserver.achievement.PlayerAchievement;

@DisplayName("BattleAchievementFacade：最小成就兼容层")
class BattleAchievementFacadeTest {

    @Test
    @DisplayName("onBattleSettled：应累计战斗胜利与击杀成就进度")
    void onBattleSettledShouldAccumulateDefaultAchievements() {
        BattleAchievementFacade facade = new BattleAchievementFacade(new AchievementManager());
        facade.init();

        facade.onBattleSettled(1001L, true, 12);
        facade.onBattleSettled(1001L, false, 8);

        PlayerAchievement firstVictory = facade.getAchievementManager()
            .getPlayerAchievement(1001L, CentralBattleConsts.FIRST_VICTORY_ID);
        PlayerAchievement totalVictory = facade.getAchievementManager()
            .getPlayerAchievement(1001L, CentralBattleConsts.TOTAL_VICTORY_ID);
        PlayerAchievement totalKills = facade.getAchievementManager()
            .getPlayerAchievement(1001L, CentralBattleConsts.TOTAL_KILLS_ID);

        assertTrue(firstVictory.isCompleted());
        assertEquals(1, firstVictory.getCurrentProgress());

        assertFalse(totalVictory.isCompleted());
        assertEquals(1, totalVictory.getCurrentProgress());

        assertFalse(totalKills.isCompleted());
        assertEquals(20, totalKills.getCurrentProgress());
    }
}
