package com.gzc.just.play.last.war.centralserver.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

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
    @DisplayName("并发取值不重复")
    void concurrentNextProducesUniqueIds() throws Exception {
        BattleIdGenerator generator = new BattleIdGenerator();
        int threads = 8;
        int perThread = 200;
        Set<Long> ids = java.util.Collections.synchronizedSet(new HashSet<>());
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        ExecutorService pool = Executors.newFixedThreadPool(threads);

        try {
            for (int i = 0; i < threads; i++) {
                pool.submit(() -> {
                    try {
                        start.await();
                        for (int j = 0; j < perThread; j++) {
                            ids.add(generator.next());
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        done.countDown();
                    }
                });
            }
            start.countDown();
            done.await();
        } finally {
            pool.shutdownNow();
        }

        assertEquals(threads * perThread, ids.size(), "并发发号不产生重复值");
        assertTrue(generator.current() >= threads * perThread);
    }
}
