package com.gzc.just.play.last.war.common.thread;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

public class VirtualScheduledExecutorTest {

    @Test
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    public void testExecuteSerialModeUsesSingleWorkerVirtualThread() throws Exception {
        VirtualScheduledExecutor ex = new VirtualScheduledExecutor("execute-serial", false);
        try {
            CountDownLatch latch = new CountDownLatch(2);
            AtomicReference<Long> t1 = new AtomicReference<>();
            AtomicReference<Long> t2 = new AtomicReference<>();
            AtomicReference<String> n1 = new AtomicReference<>();
            AtomicReference<String> n2 = new AtomicReference<>();

            ex.execute(() -> {
                t1.set(Thread.currentThread().threadId());
                n1.set(Thread.currentThread().getName());
                assertTrue(Thread.currentThread().isVirtual());
                latch.countDown();
            });

            ex.execute(() -> {
                t2.set(Thread.currentThread().threadId());
                n2.set(Thread.currentThread().getName());
                assertTrue(Thread.currentThread().isVirtual());
                latch.countDown();
            });

            assertTrue(latch.await(2, TimeUnit.SECONDS));
            assertNotNull(t1.get());
            assertNotNull(t2.get());
            assertEquals(t1.get(), t2.get(), "serial mode should run on a single worker thread");
            assertTrue(n1.get().endsWith("-worker"), "unexpected thread name: " + n1.get());
            assertEquals(n1.get(), n2.get());
        } finally {
            shutdownAndAwait(ex);
        }
    }

    @Test
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    public void testScheduleCallableCompletes() throws Exception {
        VirtualScheduledExecutor ex = new VirtualScheduledExecutor("schedule-callable", false);
        try {
            ScheduledFuture<Integer> f = ex.schedule(() -> 42, 10, TimeUnit.MILLISECONDS);
            assertEquals(42, f.get(2, TimeUnit.SECONDS));
        } finally {
            shutdownAndAwait(ex);
        }
    }

    @Test
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    public void testScheduleRunnableCompletes() throws Exception {
        VirtualScheduledExecutor ex = new VirtualScheduledExecutor("schedule-runnable", false);
        try {
            CountDownLatch latch = new CountDownLatch(1);
            ex.schedule(latch::countDown, 10, TimeUnit.MILLISECONDS);
            assertTrue(latch.await(2, TimeUnit.SECONDS));
        } finally {
            shutdownAndAwait(ex);
        }
    }

    @Test
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    public void testScheduleAtFixedRateSerialDoesNotOverlap() throws Exception {
        VirtualScheduledExecutor ex = new VirtualScheduledExecutor("fixed-rate-serial", false);
        ScheduledFuture<?> future = null;
        try {
            AtomicInteger concurrent = new AtomicInteger(0);
            AtomicInteger max = new AtomicInteger(0);
            CountDownLatch runs = new CountDownLatch(3);

            Runnable task = () -> {
                int c = concurrent.incrementAndGet();
                max.accumulateAndGet(c, Math::max);
                try {
                    Thread.sleep(80);
                } catch (InterruptedException ignore) {
                } finally {
                    concurrent.decrementAndGet();
                    runs.countDown();
                }
            };

            future = ex.scheduleAtFixedRate(task, 0, 10, TimeUnit.MILLISECONDS);
            assertTrue(runs.await(5, TimeUnit.SECONDS));

            assertEquals(1, max.get(), "serial mode should not overlap fixed-rate executions");
        } finally {
            if (future != null) {
                future.cancel(false);
            }
            shutdownAndAwait(ex);
        }
    }

    @Test
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    public void testScheduleAtFixedRateSpawnModeUsesDifferentVirtualThreadsAcrossRuns() throws Exception {
        VirtualScheduledExecutor ex = new VirtualScheduledExecutor("fixed-rate-spawn", true);
        ScheduledFuture<?> future = null;
        try {
            CountDownLatch runs = new CountDownLatch(3);
            java.util.Set<Long> threadIds = java.util.concurrent.ConcurrentHashMap.newKeySet();

            Runnable task = () -> {
                assertTrue(Thread.currentThread().isVirtual());
                threadIds.add(Thread.currentThread().threadId());
                runs.countDown();
            };

            future = ex.scheduleAtFixedRate(task, 0, 10, TimeUnit.MILLISECONDS);
            assertTrue(runs.await(2, TimeUnit.SECONDS));

            // spawn 模式：每次执行都会 startVirtualThread(...)，因此线程ID应当至少有多个
            assertTrue(threadIds.size() >= 2, "expected different threads in spawn mode, ids=" + threadIds);
        } finally {
            if (future != null) {
                future.cancel(false);
            }
            shutdownAndAwait(ex);
        }
    }

    @Test
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    public void testScheduleWithFixedDelayRespectsDelayAfterCompletion() throws Exception {
        VirtualScheduledExecutor ex = new VirtualScheduledExecutor("fixed-delay-serial", false);
        ScheduledFuture<?> future = null;
        try {
            final long taskMs = 60;
            final long delayMs = 30;
            final long toleranceMs = 20;

            List<Long> starts = Collections.synchronizedList(new ArrayList<>());
            CountDownLatch latch = new CountDownLatch(1);
            AtomicInteger runCount = new AtomicInteger(0);

            Runnable task = () -> {
                starts.add(System.nanoTime());
                try {
                    Thread.sleep(taskMs);
                } catch (InterruptedException ignore) {
                }
                if (runCount.incrementAndGet() >= 3) {
                    latch.countDown();
                }
            };

            future = ex.scheduleWithFixedDelay(task, 0, delayMs, TimeUnit.MILLISECONDS);
            assertTrue(latch.await(5, TimeUnit.SECONDS));

            assertTrue(starts.size() >= 3);
            long d1 = TimeUnit.NANOSECONDS.toMillis(starts.get(1) - starts.get(0));
            long d2 = TimeUnit.NANOSECONDS.toMillis(starts.get(2) - starts.get(1));

            long expectedMin = taskMs + delayMs - toleranceMs;
            assertTrue(d1 >= expectedMin, "fixedDelay interval too small: " + d1 + "ms");
            assertTrue(d2 >= expectedMin, "fixedDelay interval too small: " + d2 + "ms");
        } finally {
            if (future != null) {
                future.cancel(false);
            }
            shutdownAndAwait(ex);
        }
    }

    @Test
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    public void testShutdownRejectsNewTasksButLetsExistingOneShotFinish() throws Exception {
        VirtualScheduledExecutor ex = new VirtualScheduledExecutor("shutdown", false);
        try {
            ScheduledFuture<Integer> f = ex.schedule(() -> 7, 50, TimeUnit.MILLISECONDS);
            ex.shutdown();

            assertEquals(7, f.get(2, TimeUnit.SECONDS));
            assertThrows(RejectedExecutionException.class, () -> ex.schedule(() -> 1, 0, TimeUnit.MILLISECONDS));
        } finally {
            shutdownAndAwait(ex);
        }
    }

    @Test
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    public void testShutdownNowCancelsQueuedTasks() throws Exception {
        VirtualScheduledExecutor ex = new VirtualScheduledExecutor("shutdownNow", false);
        try {
            ScheduledFuture<Integer> f = ex.schedule(() -> 7, 5, TimeUnit.SECONDS);
            ex.shutdownNow();

            assertTrue(ex.isShutdown());
            assertThrows(CancellationException.class, () -> f.get(200, TimeUnit.MILLISECONDS));
            assertTrue(ex.awaitTermination(2, TimeUnit.SECONDS));
            assertTrue(ex.isTerminated());
        } finally {
            shutdownAndAwait(ex);
        }
    }

    @Test
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    public void testIsShutdownIsTerminatedLifecycle() throws Exception {
        VirtualScheduledExecutor ex = new VirtualScheduledExecutor("lifecycle", false);
        try {
            assertFalse(ex.isShutdown());
            assertFalse(ex.isTerminated());

            CountDownLatch latch = new CountDownLatch(1);
            ex.execute(latch::countDown);
            assertTrue(latch.await(2, TimeUnit.SECONDS));

            ex.shutdown();
            assertTrue(ex.isShutdown());
            assertTrue(ex.awaitTermination(2, TimeUnit.SECONDS));
            assertTrue(ex.isTerminated());
        } finally {
            shutdownAndAwait(ex);
        }
    }

    @Test
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    public void testConstructorDefaultIsSerial() throws Exception {
        VirtualScheduledExecutor ex = new VirtualScheduledExecutor("default");
        try {
            // 默认串行：两次 execute 应该落在同一个 worker 线程
            CountDownLatch latch = new CountDownLatch(2);
            AtomicLong t1 = new AtomicLong(0);
            AtomicLong t2 = new AtomicLong(0);

            ex.execute(() -> {
                t1.set(Thread.currentThread().threadId());
                latch.countDown();
            });
            ex.execute(() -> {
                t2.set(Thread.currentThread().threadId());
                latch.countDown();
            });

            assertTrue(latch.await(2, TimeUnit.SECONDS));
            assertNotEquals(0, t1.get());
            assertNotEquals(0, t2.get());
            assertEquals(t1.get(), t2.get());
        } finally {
            shutdownAndAwait(ex);
        }
    }

    @Test
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    public void testSubmitCallableReturnsValueAndRunsOnVirtualThread() throws Exception {
        VirtualScheduledExecutor ex = new VirtualScheduledExecutor("submit", false);
        try {
            var f = ex.submit(() -> {
                assertTrue(Thread.currentThread().isVirtual());
                return 123;
            });
            assertEquals(123, f.get(2, TimeUnit.SECONDS));
        } finally {
            shutdownAndAwait(ex);
        }
    }

    @Test
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    public void testSubmitRunnableWithResult() throws Exception {
        VirtualScheduledExecutor ex = new VirtualScheduledExecutor("submit-runnable", false);
        try {
            var f = ex.submit(() -> assertTrue(Thread.currentThread().isVirtual()), "ok");
            assertEquals("ok", f.get(2, TimeUnit.SECONDS));
        } finally {
            shutdownAndAwait(ex);
        }
    }

    @Test
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    public void testInvokeAllExecutesAllTasks() throws Exception {
        VirtualScheduledExecutor ex = new VirtualScheduledExecutor("invokeAll", false);
        try {
            List<java.util.concurrent.Callable<Integer>> tasks = List.of(
                    () -> 1,
                    () -> 2,
                    () -> 3
            );
            var futures = ex.invokeAll(tasks);
            assertEquals(3, futures.size());
            assertEquals(1, futures.get(0).get(2, TimeUnit.SECONDS));
            assertEquals(2, futures.get(1).get(2, TimeUnit.SECONDS));
            assertEquals(3, futures.get(2).get(2, TimeUnit.SECONDS));
        } finally {
            shutdownAndAwait(ex);
        }
    }

    @Test
    public void testFixedRateRejectsNonPositivePeriod() {
        VirtualScheduledExecutor ex = new VirtualScheduledExecutor("bad-period", false);
        try {
            assertThrows(IllegalArgumentException.class, () -> ex.scheduleAtFixedRate(() -> {
            }, 0, 0, TimeUnit.MILLISECONDS));
        } finally {
            ex.shutdownNow();
        }
    }

    @Test
    public void testFixedDelayRejectsNonPositiveDelay() {
        VirtualScheduledExecutor ex = new VirtualScheduledExecutor("bad-delay", false);
        try {
            assertThrows(IllegalArgumentException.class, () -> ex.scheduleWithFixedDelay(() -> {
            }, 0, 0, TimeUnit.MILLISECONDS));
        } finally {
            ex.shutdownNow();
        }
    }

    @Test
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    public void testPeriodicFutureGetThrowsCancellationAfterCancel() throws Exception {
        VirtualScheduledExecutor ex = new VirtualScheduledExecutor("periodic-cancel", false);
        ScheduledFuture<?> future = null;
        try {
            CountDownLatch ranOnce = new CountDownLatch(1);
            Runnable task = ranOnce::countDown;
            future = ex.scheduleAtFixedRate(task, 0, 10, TimeUnit.MILLISECONDS);
            assertTrue(ranOnce.await(2, TimeUnit.SECONDS));

            assertTrue(future.cancel(false));
            ScheduledFuture<?> f = future;
            assertNotNull(f);
            assertThrows(CancellationException.class, () -> f.get(1, TimeUnit.SECONDS));
        } finally {
            if (future != null) {
                future.cancel(false);
            }
            shutdownAndAwait(ex);
        }
    }

    @Test
    @Timeout(value = 10, unit = TimeUnit.SECONDS)
    public void testShutdownStopsPeriodicTask() throws Exception {
        VirtualScheduledExecutor ex = new VirtualScheduledExecutor("periodic-shutdown", false);
        ScheduledFuture<?> future = null;
        try {
            CountDownLatch ranOnce = new CountDownLatch(1);
            future = ex.scheduleAtFixedRate(ranOnce::countDown, 0, 10, TimeUnit.MILLISECONDS);
            assertTrue(ranOnce.await(2, TimeUnit.SECONDS));

            ex.shutdown();
            ScheduledFuture<?> f = future;
            assertNotNull(f);
            assertThrows(CancellationException.class, () -> f.get(2, TimeUnit.SECONDS));
        } finally {
            if (future != null) {
                future.cancel(false);
            }
            shutdownAndAwait(ex);
        }
    }

    private static void shutdownAndAwait(VirtualScheduledExecutor ex) throws InterruptedException {
        if (ex == null) {
            return;
        }
        ex.shutdownNow();
        ex.awaitTermination(2, TimeUnit.SECONDS);
    }
}
