package com.gzc.just.play.last.war.common.thread;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.DelayQueue;
import java.util.concurrent.Delayed;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.CancellationException;

/**
 * 基于 Java21 虚拟线程的 {@link ScheduledExecutorService} 实现。
 *
 * <p>设计目标：
 * - 不创建自定义平台线程池（允许 JVM carrier）。
 * - 单个虚拟线程作为调度循环（DelayQueue），不被任务执行阻塞。
 * - 每次触发时用新的虚拟线程执行任务。
 *
 * <p>注意：这是一个“基础设施”实现，主要覆盖工程内使用到的 schedule/scheduleAtFixedRate/scheduleWithFixedDelay。
 */
public final class VirtualScheduledExecutor extends AbstractExecutorService implements ScheduledExecutorService {

    private final String name;
    private final DelayQueue<ScheduledTask<?>> queue = new DelayQueue<>();
    private final java.util.concurrent.atomic.AtomicBoolean shutdown = new java.util.concurrent.atomic.AtomicBoolean(false);
    private final CountDownLatch terminated = new CountDownLatch(1);
    private final Thread schedulerThread;

    public VirtualScheduledExecutor(String name) {
        final String tmp = "vt-scheduler";
        this.name = (name == null || name.isBlank()) ? tmp : (tmp + "-" + name);
        this.schedulerThread = Thread.ofVirtual().name(this.name).start(this::runLoop);
    }

    private void runLoop() {
        try {
            while (true) {
                if (shutdown.get() && queue.isEmpty()) {
                    return;
                }

                ScheduledTask<?> task;
                try {
                    task = shutdown.get() ? queue.poll(200, TimeUnit.MILLISECONDS) : queue.take();
                } catch (InterruptedException e) {
                    continue;
                }

                if (task == null || task.isCancelled()) {
                    continue;
                }

                task.fire();
            }
        } finally {
            terminated.countDown();
        }
    }

    @Override
    public void shutdown() {
        if (shutdown.compareAndSet(false, true)) {
            schedulerThread.interrupt();
        }
    }

    @Override
    public List<Runnable> shutdownNow() {
        shutdown();

        List<ScheduledTask<?>> drained = new ArrayList<>();
        queue.drainTo(drained);
        for (ScheduledTask<?> st : drained) {
            st.cancel(false);
        }
        return new ArrayList<Runnable>(drained);
    }

    @Override
    public boolean isShutdown() {
        return shutdown.get();
    }

    @Override
    public boolean isTerminated() {
        return terminated.getCount() == 0;
    }

    @Override
    public boolean awaitTermination(long timeout, TimeUnit unit) throws InterruptedException {
        return terminated.await(timeout, unit);
    }

    @Override
    public void execute(Runnable command) {
        Objects.requireNonNull(command, "command");
        ensureNotShutdown();
        Thread.startVirtualThread(command);
    }

    @Override
    public ScheduledFuture<?> schedule(Runnable command, long delay, TimeUnit unit) {
        Objects.requireNonNull(command, "command");
        Objects.requireNonNull(unit, "unit");
        return schedule(java.util.concurrent.Executors.callable(command, null), delay, unit);
    }

    @Override
    public <V> ScheduledFuture<V> schedule(Callable<V> callable, long delay, TimeUnit unit) {
        Objects.requireNonNull(callable, "callable");
        Objects.requireNonNull(unit, "unit");
        ensureNotShutdown();

        long triggerNanos = System.nanoTime() + unit.toNanos(delay);
        ScheduledTask<V> task = ScheduledTask.oneShot(callable, triggerNanos, this);
        queue.offer(task);
        return task;
    }

    @Override
    public ScheduledFuture<?> scheduleAtFixedRate(Runnable command, long initialDelay, long period, TimeUnit unit) {
        Objects.requireNonNull(command, "command");
        Objects.requireNonNull(unit, "unit");
        if (period <= 0) {
            throw new IllegalArgumentException("period must be > 0");
        }
        ensureNotShutdown();

        long first = System.nanoTime() + unit.toNanos(initialDelay);
        long p = unit.toNanos(period);
        ScheduledTask<?> task = ScheduledTask.fixedRate(command, first, p, this);
        queue.offer(task);
        return task;
    }

    @Override
    public ScheduledFuture<?> scheduleWithFixedDelay(Runnable command, long initialDelay, long delay, TimeUnit unit) {
        Objects.requireNonNull(command, "command");
        Objects.requireNonNull(unit, "unit");
        if (delay <= 0) {
            throw new IllegalArgumentException("delay must be > 0");
        }
        ensureNotShutdown();

        long first = System.nanoTime() + unit.toNanos(initialDelay);
        long d = unit.toNanos(delay);
        ScheduledTask<?> task = ScheduledTask.fixedDelay(command, first, d, this);
        queue.offer(task);
        return task;
    }

    private void ensureNotShutdown() {
        if (shutdown.get()) {
            throw new RejectedExecutionException("Executor already shutdown");
        }
    }

    private void reschedule(ScheduledTask<?> task) {
        if (shutdown.get() || task.isCancelled()) {
            return;
        }
        queue.offer(task);
    }

    private static final class ScheduledTask<V> implements Runnable, ScheduledFuture<V>, Delayed {
        private final VirtualScheduledExecutor owner;
        private final Callable<V> callable;

        // >0 fixed-rate, <0 fixed-delay, 0 one-shot
        private final long periodNanos;
        private volatile long deadlineNanos;

        // one-shot only
        private final CompletableFuture<V> oneShotResult;
        // periodic only
        private final CountDownLatch periodicDone;

        private volatile boolean cancelled;

        private ScheduledTask(VirtualScheduledExecutor owner,
                              Callable<V> callable,
                              long deadlineNanos,
                              long periodNanos,
                              CompletableFuture<V> oneShotResult,
                              CountDownLatch periodicDone) {
            this.owner = owner;
            this.callable = callable;
            this.deadlineNanos = deadlineNanos;
            this.periodNanos = periodNanos;
            this.oneShotResult = oneShotResult;
            this.periodicDone = periodicDone;
        }

        static <V> ScheduledTask<V> oneShot(Callable<V> callable, long deadlineNanos, VirtualScheduledExecutor owner) {
            return new ScheduledTask<>(owner, callable, deadlineNanos, 0L, new CompletableFuture<>(), null);
        }

        static ScheduledTask<?> fixedRate(Runnable runnable, long firstDeadlineNanos, long periodNanos, VirtualScheduledExecutor owner) {
            Callable<Object> c = java.util.concurrent.Executors.callable(runnable, null);
            return new ScheduledTask<>(owner, c, firstDeadlineNanos, Math.max(1L, periodNanos), null, new CountDownLatch(1));
        }

        static ScheduledTask<?> fixedDelay(Runnable runnable, long firstDeadlineNanos, long delayNanos, VirtualScheduledExecutor owner) {
            Callable<Object> c = java.util.concurrent.Executors.callable(runnable, null);
            return new ScheduledTask<>(owner, c, firstDeadlineNanos, -Math.max(1L, delayNanos), null, new CountDownLatch(1));
        }

        void fire() {
            if (cancelled) {
                return;
            }

            if (!isPeriodic()) {
                // one-shot
                owner.execute(() -> {
                    try {
                        V v = callable.call();
                        oneShotResult.complete(v);
                    } catch (Throwable t) {
                        oneShotResult.completeExceptionally(t);
                    }
                });
                return;
            }

            // periodic
            if (periodNanos > 0) {
                // fixed-rate: reschedule immediately based on previous deadline
                deadlineNanos = deadlineNanos + periodNanos;
                owner.reschedule(this);
                owner.execute(this);
            } else {
                // fixed-delay: reschedule after task finishes
                owner.execute(() -> {
                    try {
                        run();
                        if (!cancelled && !owner.isShutdown()) {
                            deadlineNanos = System.nanoTime() + (-periodNanos);
                            owner.reschedule(this);
                        }
                    } catch (Throwable t) {
                        cancel(false);
                    }
                });
            }
        }

        private boolean isPeriodic() {
            return periodNanos != 0L;
        }

        @Override
        public void run() {
            if (cancelled) {
                return;
            }
            try {
                callable.call();
            } catch (Throwable t) {
                // periodic: any exception cancels subsequent executions
                cancel(false);
            }
        }

        @Override
        public long getDelay(TimeUnit unit) {
            return unit.convert(deadlineNanos - System.nanoTime(), TimeUnit.NANOSECONDS);
        }

        @Override
        public int compareTo(Delayed o) {
            if (o == this) {
                return 0;
            }
            long diff = getDelay(TimeUnit.NANOSECONDS) - o.getDelay(TimeUnit.NANOSECONDS);
            return diff < 0 ? -1 : (diff > 0 ? 1 : 0);
        }

        @Override
        public boolean cancel(boolean mayInterruptIfRunning) {
            cancelled = true;
            owner.queue.remove(this);
            if (oneShotResult != null) {
                oneShotResult.cancel(mayInterruptIfRunning);
            }
            if (periodicDone != null) {
                periodicDone.countDown();
            }
            return true;
        }

        @Override
        public boolean isCancelled() {
            return cancelled;
        }

        @Override
        public boolean isDone() {
            if (oneShotResult != null) {
                return oneShotResult.isDone();
            }
            return cancelled;
        }

        @Override
        public V get() throws InterruptedException, ExecutionException {
            if (oneShotResult != null) {
                return oneShotResult.get();
            }
            // periodic: never completes normally
            periodicDone.await();
            throw new CancellationException("Periodic task cancelled");
        }

        @Override
        public V get(long timeout, TimeUnit unit) throws InterruptedException, ExecutionException, TimeoutException {
            if (oneShotResult != null) {
                return oneShotResult.get(timeout, unit);
            }
            if (periodicDone.await(timeout, unit)) {
                throw new CancellationException("Periodic task cancelled");
            }
            throw new TimeoutException();
        }
    }
}
