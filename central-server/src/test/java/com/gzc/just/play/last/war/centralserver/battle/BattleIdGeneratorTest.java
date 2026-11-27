package com.gzc.just.play.last.war.centralserver.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("BattleIdGenerator：全局唯一 battleId 发号器")
class BattleIdGeneratorTest {

    @Test
    @DisplayName("首个 battleId 为 1 且后续严格递增（对齐 C++ ++m_un64MaxBattleID，初值 0）")
    void nextStartsAtOneAndIncrements() {
        BattleIdGenerator generator = new BattleIdGenerator();

        assertEquals(0L, generator.current(), "未发号时计数为 0");
        assertEquals(1L, generator.next(), "首个 battleId 为 1");
        assertEquals(2L, generator.next());
        assertEquals(3L, generator.next());
        assertEquals(3L, generator.current());
    }

    @Test
    @DisplayName("raiseTo 只升不降：上报值更大时续号，更小时保持原值")
    void raiseToOnlyMovesForward() {
        BattleIdGenerator generator = new BattleIdGenerator();
        generator.next();
        generator.next();

        generator.raiseTo(500L);
        assertEquals(500L, generator.current(), "收到更大的 maxbattleid 后计数被拉高");
        assertEquals(501L, generator.next(), "续号后发出的新号大于上报值");

        generator.raiseTo(300L);
        assertEquals(501L, generator.current(), "更小的上报值不回退计数");
        assertEquals(502L, generator.next());
    }

    @Test
    @DisplayName("连续发号 SHALL 严格递增且无重复（单线程归属）")
    void nextProducesStrictlyIncreasingIds() {
        BattleIdGenerator generator = new BattleIdGenerator();
        int total = 1600;

        for (int i = 1; i <= total; i++) {
            assertEquals((long) i, generator.next(), "单线程归属下前自增 SHALL 严格递增");
        }
        assertEquals((long) total, generator.current());
    }
}
