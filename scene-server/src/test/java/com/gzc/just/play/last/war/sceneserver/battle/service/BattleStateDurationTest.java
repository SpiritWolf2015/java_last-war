package com.gzc.just.play.last.war.sceneserver.battle.service;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 验证战斗状态持续时间与 C++ 对齐。
 * 对齐 C++ CSSBattle 中的状态持续时间定义。
 */
public class BattleStateDurationTest {

    /**
     * 验证英雄选择阶段持续时间与 C++ 对齐。
     * C++ 中对应 eSSBS_SelectHero 阶段的持续时间。
     */
    @Test
    void testSelectHeroDurationAlignedWithCpp() {
        // C++ 中英雄选择阶段通常为 60 秒
        long expectedDuration = 60_000L; // 60 seconds in milliseconds
        assertEquals(expectedDuration, BattleService.SELECT_HERO_DURATION_MS,
            "SELECT_HERO duration should be 60 seconds (aligned with C++)");
    }

    /**
     * 验证符文选择阶段持续时间与 C++ 对齐。
     * C++ 中对应 eSSBS_SelectRune 阶段的持续时间。
     */
    @Test
    void testSelectRuneDurationAlignedWithCpp() {
        // C++ 中符文选择阶段通常为 10 秒
        long expectedDuration = 10_000L; // 10 seconds in milliseconds
        assertEquals(expectedDuration, BattleService.SELECT_RUNE_DURATION_MS,
            "SELECT_RUNE duration should be 10 seconds (aligned with C++)");
    }

    /**
     * 验证加载阶段持续时间与 C++ 对齐。
     * C++ 中对应 eSSBS_Loading 阶段的持续时间。
     */
    @Test
    void testLoadingDurationAlignedWithCpp() {
        // C++ 中加载阶段通常为 15 秒
        long expectedDuration = 15_000L; // 15 seconds in milliseconds
        assertEquals(expectedDuration, BattleService.LOADING_DURATION_MS,
            "LOADING duration should be 15 seconds (aligned with C++)");
    }

    /**
     * 验证所有状态持续时间之和合理。
     * 英雄选择 + 符文选择 + 加载 = 85 秒（不包括战斗进行中）。
     */
    @Test
    void testTotalPreparationDurationReasonable() {
        long totalPreparationDuration = BattleService.SELECT_HERO_DURATION_MS
            + BattleService.SELECT_RUNE_DURATION_MS
            + BattleService.LOADING_DURATION_MS;
        
        // 总准备时间应该在 60-120 秒之间（合理范围）
        assertTrue(totalPreparationDuration >= 60_000L && totalPreparationDuration <= 120_000L,
            "Total preparation duration should be between 60-120 seconds");
    }

    /**
     * 验证状态持续时间为正数。
     * 所有状态持续时间必须大于 0。
     */
    @Test
    void testAllDurationsArePositive() {
        assertTrue(BattleService.SELECT_HERO_DURATION_MS > 0, "SELECT_HERO duration must be positive");
        assertTrue(BattleService.SELECT_RUNE_DURATION_MS > 0, "SELECT_RUNE duration must be positive");
        assertTrue(BattleService.LOADING_DURATION_MS > 0, "LOADING duration must be positive");
    }
}
