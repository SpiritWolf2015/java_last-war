package com.gzc.just.play.last.war.centralserver.global;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;

/**
 * 中心服全局 actor 定时注册表回归：首次立即触发、actor 线程归属、按间隔触发、
 * 单任务异常兜底与注册参数校验。驱动时钟为 50ms，故测试用可分辨的 50 / 200ms 间隔，
 * 不对触发次数做精确计数断言（tick 会量化小于 50ms 的间隔）。
 */
@DisplayName("CentralGlobalActorRuntime：定时注册表")
class CentralPeriodicTaskTest {

    @Test
    @DisplayName("注册参数 SHALL 校验：间隔须为正、任务非空")
    void registerShallValidateArguments() {
        CentralGlobalActorRuntime actor = new CentralGlobalActorRuntime();
        assertThrows(IllegalArgumentException.class, () -> actor.registerPeriodicTask(0L, () -> { }));
        assertThrows(IllegalArgumentException.class, () -> actor.registerPeriodicTask(-1L, () -> { }));
        assertThrows(NullPointerException.class, () -> actor.registerPeriodicTask(50L, null));
        assertEquals(0, actor.getPeriodicTaskCount());
    }

    @Test
    @DisplayName("首次 tick SHALL 立即触发，对齐原 initialDelay=0")
    void firstTickShallTriggerImmediately() throws Exception {
        CentralGlobalActorRuntime actor = new CentralGlobalActorRuntime();
        CountDownLatch fired = new CountDownLatch(1);
        actor.registerPeriodicTask(60_000L, fired::countDown);
        assertEquals(1, actor.getPeriodicTaskCount());
        assertTrue(actor.start());
        try {
            assertTrue(fired.await(2, TimeUnit.SECONDS), "first tick should trigger the task immediately");
            assertEquals(0L, fired.getCount());
        } finally {
            actor.shutdown();
        }
    }

    @Test
    @DisplayName("定时任务 SHALL 在全局 actor 线程内执行（单线程主循环语义）")
    void tasksShallRunInActorThread() throws Exception {
        CentralGlobalActorRuntime actor = new CentralGlobalActorRuntime();
        CountDownLatch fired = new CountDownLatch(1);
        AtomicReference<String> threadName = new AtomicReference<>();
        actor.registerPeriodicTask(60_000L, () -> {
            threadName.set(Thread.currentThread().getName());
            fired.countDown();
        });
        assertTrue(actor.start());
        try {
            assertTrue(fired.await(2, TimeUnit.SECONDS));
            assertTrue(threadName.get().contains("central-global-actor"),
                "task should run on the global actor thread, actual=" + threadName.get());
        } finally {
            actor.shutdown();
        }
    }

    @Test
    @DisplayName("不同间隔的任务 SHALL 按各自间隔触发，互不干扰")
    void tasksShallTriggerAtOwnIntervals() throws Exception {
        CentralGlobalActorRuntime actor = new CentralGlobalActorRuntime();
        AtomicInteger fast = new AtomicInteger();
        AtomicInteger slow = new AtomicInteger();
        actor.registerPeriodicTask(50L, fast::incrementAndGet);
        actor.registerPeriodicTask(200L, slow::incrementAndGet);
        assertEquals(2, actor.getPeriodicTaskCount());
        assertTrue(actor.start());
        try {
            long deadline = System.currentTimeMillis() + 2000L;
            while (slow.get() < 2 && System.currentTimeMillis() < deadline) {
                Thread.sleep(10L);
            }
            assertTrue(slow.get() >= 2, "slow task should fire at least twice");
            assertTrue(fast.get() > slow.get(), "fast task should fire more often than slow task");
        } finally {
            actor.shutdown();
        }
    }

    @Test
    @DisplayName("单个任务抛异常 SHALL NOT 影响其它任务与主循环")
    void failingTaskShallNotBlockOthers() throws Exception {
        CentralGlobalActorRuntime actor = new CentralGlobalActorRuntime();
        AtomicInteger healthy = new AtomicInteger();
        actor.registerPeriodicTask(50L, () -> {
            throw new IllegalStateException("expected task failure");
        });
        actor.registerPeriodicTask(50L, healthy::incrementAndGet);
        assertTrue(actor.start());
        try {
            CountDownLatch done = new CountDownLatch(1);
            assertTrue(actor.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, done::countDown));
            assertTrue(done.await(2, TimeUnit.SECONDS), "actor loop must stay alive after task exception");
            long deadline = System.currentTimeMillis() + 2000L;
            while (healthy.get() < 2 && System.currentTimeMillis() < deadline) {
                Thread.sleep(10L);
            }
            assertTrue(healthy.get() >= 2, "healthy task should keep firing after a failing task");
        } finally {
            actor.shutdown();
        }
    }
}
