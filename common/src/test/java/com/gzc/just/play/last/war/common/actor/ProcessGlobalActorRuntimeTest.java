package com.gzc.just.play.last.war.common.actor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 进程全局 actor 通用骨架回归：命令边界（与 scene 骨架行为一致）与逐服可配 tick 节拍。
 */
@DisplayName("ProcessGlobalActorRuntime：通用骨架与 tick 节拍")
class ProcessGlobalActorRuntimeTest {

    @Test
    @DisplayName("无 tick 时命令 SHALL 按投递顺序串行执行")
    void commandsShouldExecuteSeriallyInSubmitOrder() throws Exception {
        ProcessGlobalActorRuntime runtime = new ProcessGlobalActorRuntime("test-no-tick");
        assertEquals(0L, runtime.getTickIntervalMillis());
        assertTrue(runtime.start());
        try {
            List<Integer> executed = new ArrayList<>();
            CountDownLatch done = new CountDownLatch(3);
            for (int i = 0; i < 3; i++) {
                int index = i;
                assertTrue(runtime.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, () -> {
                    executed.add(index);
                    done.countDown();
                }));
            }
            assertTrue(done.await(2, TimeUnit.SECONDS));
            assertEquals(List.of(0, 1, 2), executed);
        } finally {
            runtime.shutdown();
        }
    }

    @Test
    @DisplayName("队列满 SHALL 显式失败而非静默丢弃")
    void inboxShouldRejectWhenFull() {
        ProcessGlobalInbox inbox = new ProcessGlobalInbox(1);
        assertTrue(inbox.offer(() -> {
        }));
        assertFalse(inbox.offer(() -> {
        }));
        assertEquals(1, inbox.size());
    }

    @Test
    @DisplayName("单条命令异常 SHALL 被兜底且 actor 继续执行后续命令")
    void exceptionShouldNotStopActor() throws Exception {
        ProcessGlobalActorRuntime runtime = new ProcessGlobalActorRuntime("test-command-error");
        assertTrue(runtime.start());
        try {
            CountDownLatch done = new CountDownLatch(1);
            assertTrue(runtime.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, () -> {
                throw new IllegalStateException("boom");
            }));
            assertTrue(runtime.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, done::countDown));
            assertTrue(done.await(2, TimeUnit.SECONDS));
            assertTrue(runtime.isRunning());
        } finally {
            runtime.shutdown();
        }
    }

    @Test
    @DisplayName("shutdown 后 SHALL 拒收新命令")
    void shouldRejectCommandsAfterShutdown() {
        ProcessGlobalActorRuntime runtime = new ProcessGlobalActorRuntime("test-shutdown");
        assertTrue(runtime.start());
        runtime.shutdown();
        assertFalse(runtime.isRunning());
        assertFalse(runtime.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, () -> {
        }));
    }

    @Test
    @DisplayName("配置 tick 后 SHALL 按间隔在 actor 线程内周期性触发")
    void tickShouldFirePeriodically() throws Exception {
        AtomicInteger ticks = new AtomicInteger();
        CountDownLatch threeTicks = new CountDownLatch(3);
        ProcessGlobalActorRuntime runtime = new ProcessGlobalActorRuntime("test-tick",
            new ProcessGlobalInbox(), 20L, now -> {
                ticks.incrementAndGet();
                threeTicks.countDown();
            });
        assertEquals(20L, runtime.getTickIntervalMillis());
        assertTrue(runtime.start());
        try {
            assertTrue(threeTicks.await(2, TimeUnit.SECONDS));
            assertTrue(ticks.get() >= 3);
        } finally {
            runtime.shutdown();
        }
    }

    @Test
    @DisplayName("配置 tick 时命令 SHALL 仍能及时执行（命令到达唤醒 poll）")
    void commandsShouldStillExecuteWithTickConfigured() throws Exception {
        ProcessGlobalActorRuntime runtime = new ProcessGlobalActorRuntime("test-tick-command",
            new ProcessGlobalInbox(), 1000L, now -> {
            });
        assertTrue(runtime.start());
        try {
            CountDownLatch done = new CountDownLatch(1);
            assertTrue(runtime.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, done::countDown));
            assertTrue(done.await(2, TimeUnit.SECONDS));
        } finally {
            runtime.shutdown();
        }
    }

    @Test
    @DisplayName("tick 回调异常 SHALL 被兜底且不终止后续 tick")
    void tickExceptionShouldNotStopLoop() throws Exception {
        AtomicInteger ticks = new AtomicInteger();
        CountDownLatch laterTicks = new CountDownLatch(2);
        ProcessGlobalActorRuntime runtime = new ProcessGlobalActorRuntime("test-tick-error",
            new ProcessGlobalInbox(), 20L, now -> {
                if (ticks.incrementAndGet() == 1) {
                    throw new IllegalStateException("boom");
                }
                laterTicks.countDown();
            });
        assertTrue(runtime.start());
        try {
            assertTrue(laterTicks.await(2, TimeUnit.SECONDS));
            assertTrue(ticks.get() >= 3);
            assertTrue(runtime.isRunning());
        } finally {
            runtime.shutdown();
        }
    }

    @Test
    @DisplayName("tickIntervalMillis 与 tickAction SHALL 成对提供")
    void tickConfigShallBePaired() {
        assertThrows(IllegalArgumentException.class,
            () -> new ProcessGlobalActorRuntime("t", new ProcessGlobalInbox(), 20L, null));
        assertThrows(IllegalArgumentException.class,
            () -> new ProcessGlobalActorRuntime("t", new ProcessGlobalInbox(), 0L, now -> {
            }));
    }
}
