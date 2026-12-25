package com.gzc.just.play.last.war.balanceserver.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;

/** 服务器 ID 分配器的定向单测（场景 B1.1）。 */
class ServerIdAllocatorTest {

    /** apply 按原子序列递增，与传入的键无关。 */
    @Test
    void shouldAllocateIncreasingIds() {
        AtomicLong generator = new AtomicLong(10000);
        ServerIdAllocator allocator = new ServerIdAllocator(generator::incrementAndGet);

        assertEquals(10001L, allocator.apply("scene-server@h1:50001"));
        assertEquals(10002L, allocator.apply("scene-server@h2:50002"));
        assertEquals(10003L, allocator.apply("gate-server@h3:40001"));
        assertEquals(10003L, generator.get());
    }
}
