package com.gzc.just.play.last.war.common.thread;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

public class VirtualExecutorsTest {

    @Test
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    public void testNewVirtualPerTaskExecutorRunsOnVirtualThreads() throws Exception {
        ExecutorService executor = VirtualExecutors.newVirtualPerTaskExecutor("unit-test");
        try {
            var f = executor
                .submit(() -> new ThreadInfo(Thread.currentThread().isVirtual(), Thread.currentThread().getName()));
            ThreadInfo info = f.get(2, TimeUnit.SECONDS);

            assertTrue(info.isVirtual, "expected virtual thread");
            assertTrue(info.name.startsWith("vt-unit-test-"), "unexpected thread name: " + info.name);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    public void testNewVirtualFixedExecutorRunsOnVirtualWorkerThreads() throws Exception {
        ExecutorService executor = VirtualExecutors.newVirtualFixedExecutor(2, "fixed-test");
        try {
            List<CompletableFuture<ThreadInfo>> futures = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                CompletableFuture<ThreadInfo> f = new CompletableFuture<>();
                executor.execute(() -> f
                    .complete(new ThreadInfo(Thread.currentThread().isVirtual(), Thread.currentThread().getName())));
                futures.add(f);
            }

            for (CompletableFuture<ThreadInfo> f : futures) {
                ThreadInfo info = f.get(2, TimeUnit.SECONDS);
                assertTrue(info.isVirtual, "expected virtual thread");
                assertTrue(info.name.startsWith("vt-fixed-fixed-test-worker-"), "unexpected thread name: " + info.name);
            }
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    public void testNewVirtualScheduledExecutorFactoryMethods() {
        ScheduledExecutorService serial = VirtualExecutors.newVirtualScheduledExecutor("sched-serial");
        ScheduledExecutorService concurrent = VirtualExecutors.newVirtualScheduledExecutor("sched-concurrent", true);
        try {
            assertNotNull(serial);
            assertNotNull(concurrent);
        } finally {
            serial.shutdownNow();
            concurrent.shutdownNow();
        }
    }

    @Test
    public void testNewVirtualFixedExecutorRejectsBadParallelism() {
        assertThrows(IllegalArgumentException.class, () -> VirtualExecutors.newVirtualFixedExecutor(0, "x"));
        assertThrows(IllegalArgumentException.class, () -> VirtualExecutors.newVirtualFixedExecutor(-1, "x"));
    }

    @Test
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    public void testVirtualFixedExecutorRejectsAfterShutdown() throws Exception {
        ExecutorService executor = VirtualExecutors.newVirtualFixedExecutor(1, "shutdown-test");
        try {
            executor.shutdownNow();
            assertTrue(executor.isShutdown());
            assertThrows(java.util.concurrent.RejectedExecutionException.class, () -> executor.execute(() -> {
            }));
        } finally {
            executor.shutdownNow();
        }
    }

    private record ThreadInfo(boolean isVirtual, String name) {
    }
}
