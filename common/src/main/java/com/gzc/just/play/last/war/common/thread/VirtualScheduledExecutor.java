package com.gzc.just.play.last.war.common.thread;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.DelayQueue;
import java.util.concurrent.Delayed;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 基于 Java21 虚拟线程的 {@link ScheduledExecutorService} 实现。
 *
 * <p>设计目标：
 * - 不创建自定义平台线程池（允许 JVM carrier）。
 * - 使用 DelayQueue 做时间轮询。
 * - 支持两种执行语义（通过布尔开关控制）：
 *   1) 每次触发新虚拟线程执行（每次执行都运行在不同虚拟线程上；常用于不共享状态/高吞吐任务）
 *   2) 单个 worker 虚拟线程串行执行（语义更接近单线程 ScheduledExecutorService，适合有状态定时任务）
 *
 * <p>注意：这是一个“基础设施”实现，主要覆盖工程内使用到的 schedule/scheduleAtFixedRate/scheduleWithFixedDelay。
 */
public final class VirtualScheduledExecutor extends AbstractExecutorService implements ScheduledExecutorService {

    private final String name;

    /**
     * true: 每次触发启动一个新的虚拟线程执行任务（每次执行在不同虚拟线程上）
     * false: 所有任务在单个 worker 虚拟线程中串行执行
     */
    private final boolean spawnVirtualThreadPerExecution;

    private final DelayQueue<ScheduledTask<?>> queue = new DelayQueue<>();
    private final AtomicBoolean shutdown = new AtomicBoolean(false);

    /**
     * 任务执行通道：
     * - 并发模式：直接 startVirtualThread，不需要队列
     * - 串行模式：由 workerThread 从 workQueue 串行消费
     */
    private final BlockingQueue<WorkItem> workQueue;
    private final Thread workerThread;

    /**
     * 正在执行（或已提交等待执行）的任务数量。
     * 用于在 shutdown 时等待已提交任务自然结束，避免 executor 提前进入 terminated。
     */
    private final AtomicInteger activeExecutions = new AtomicInteger(0);

    private final CountDownLatch terminated;
    private final Thread schedulerThread;

    /**
     * 默认：串行执行，更接近 JDK 单线程 ScheduledExecutorService 语义。
     */
    public VirtualScheduledExecutor(String name) {
        this(name, false);
    }

    public VirtualScheduledExecutor(String name, boolean spawnVirtualThreadPerExecution) {
        final String tmp = "vt-scheduler";
        this.name = (name == null || name.isBlank()) ? tmp : (tmp + "-" + name);
        this.spawnVirtualThreadPerExecution = spawnVirtualThreadPerExecution;

        if (spawnVirtualThreadPerExecution) {
            this.workQueue = null;
            this.workerThread = null;
            this.terminated = new CountDownLatch(1);
        } else {
            this.workQueue = new LinkedBlockingQueue<>();
            this.terminated = new CountDownLatch(2);
            this.workerThread = Thread.ofVirtual().name(this.name + "-worker").start(this::workerLoop);
        }

        this.schedulerThread = Thread.ofVirtual().name(this.name + "-scheduler").start(this::runLoop);
    }

    private void runLoop() {
        try {
            while (true) {
                if (shutdown.get()
                        && queue.isEmpty()
                        && activeExecutions.get() == 0
                        && (workQueue == null || workQueue.isEmpty())) {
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

                task.trigger();
            }
        } finally {
            terminated.countDown();
        }
    }

    private void workerLoop() {
        try {
            while (true) {
                if (shutdown.get()
                        && (workQueue == null || workQueue.isEmpty())
                        && queue.isEmpty()
                        && activeExecutions.get() == 0) {
                    return;
                }

                WorkItem item;
                try {
                    item = shutdown.get() ? workQueue.poll(200, TimeUnit.MILLISECONDS) : workQueue.take();
                } catch (InterruptedException e) {
                    continue;
                }

                if (item == null) {
                    continue;
                }

                try {
                    item.run();
                } catch (Throwable ignore) {
                    // ExecutorService contract: swallow exceptions here (Future will capture for submit())
                }
            }
        } finally {
            terminated.countDown();
        }
    }

    @Override
    public void shutdown() {
        if (shutdown.compareAndSet(false, true)) {
            schedulerThread.interrupt();
            if (workerThread != null) {
                workerThread.interrupt();
            }
        }
    }

    @Override
    public List<Runnable> shutdownNow() {
        shutdown();

        List<Runnable> pending = new ArrayList<>();

        List<ScheduledTask<?>> drained = new ArrayList<>();
        // DelayQueue 的 drainTo/poll 只会返回“到期”的任务，这里需要把未到期的也清出来
        for (ScheduledTask<?> st : queue) {
            drained.add(st);
        }
        queue.clear();
        for (ScheduledTask<?> st : drained) {
            st.cancel(false);
        }
        pending.addAll(drained);

        if (workQueue != null) {
            List<WorkItem> drainedWork = new ArrayList<>();
            workQueue.drainTo(drainedWork);
            // 这些任务不会再被 worker 执行，需要显式 cancel 以释放 activeExecutions，并取消对应的 Future
            for (WorkItem wi : drainedWork) {
                wi.cancel();
            }
            pending.addAll(drainedWork);
        }

        return pending;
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
        dispatch(command);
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

    /**
     * executor 内部派发任务。
     *
     * <p>注意：这个方法不做 shutdown 拒绝检查。
     * shutdown 之后，JDK 语义允许继续执行已提交/已入队的任务（除非 shutdownNow）。
     */
    private void dispatch(Runnable runnable) {
        Objects.requireNonNull(runnable, "runnable");

        activeExecutions.incrementAndGet();

        if (spawnVirtualThreadPerExecution) {
            Thread.startVirtualThread(() -> {
                try {
                    runnable.run();
                } finally {
                    activeExecutions.decrementAndGet();
                }
            });
            return;
        }

        Runnable cancelHook = null;
        if (runnable instanceof ScheduledTask<?> st) {
            cancelHook = () -> st.cancel(false);
        }
        workQueue.offer(new WorkItem(runnable, cancelHook, activeExecutions));
    }

    private void reschedule(ScheduledTask<?> task) {
        if (task.isCancelled()) {
            return;
        }
        // shutdown 之后默认不再继续周期任务（对齐 ScheduledThreadPoolExecutor 默认策略）
        if (shutdown.get()) {
            task.cancel(false);
            return;
        }
        queue.offer(task);
    }

    private static final class WorkItem implements Runnable {
        private final Runnable task;
        private final Runnable cancelHook;
        private final AtomicInteger activeExecutions;
        private final AtomicBoolean finished = new AtomicBoolean(false);

        private WorkItem(Runnable task, Runnable cancelHook, AtomicInteger activeExecutions) {
            this.task = task;
            this.cancelHook = cancelHook;
            this.activeExecutions = activeExecutions;
        }

        @Override
        public void run() {
            try {
                task.run();
            } finally {
                finishOnce();
            }
        }

        void cancel() {
            try {
                if (cancelHook != null) {
                    cancelHook.run();
                }
            } finally {
                finishOnce();
            }
        }

        private void finishOnce() {
            if (finished.compareAndSet(false, true)) {
                activeExecutions.decrementAndGet();
            }
        }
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

        void trigger() {
            if (cancelled) {
                return;
            }
            owner.dispatch(this);
        }

        private boolean isPeriodic() {
            return periodNanos != 0L;
        }

        @Override
        public void run() {
            if (cancelled) {
                return;
            }

            if (!isPeriodic()) {
                // one-shot
                try {
                    V v = callable.call();
                    oneShotResult.complete(v);
                } catch (Throwable t) {
                    oneShotResult.completeExceptionally(t);
                }
                return;
            }

            // periodic
            try {
                callable.call();
            } catch (Throwable t) {
                // periodic: any exception cancels subsequent executions
                cancel(false);
                return;
            }

            if (cancelled) {
                return;
            }

            if (owner.isShutdown()) {
                // 对齐默认策略：shutdown 后不再继续周期任务，同时让 future 进入 done（避免 get() 永久阻塞）
                cancel(false);
                return;
            }

            // 执行完再重调度：避免积压/提前多次入队
            if (periodNanos > 0) {
                // fixed-rate: based on previous scheduled time
                deadlineNanos = deadlineNanos + periodNanos;
            } else {
                // fixed-delay: based on completion time
                deadlineNanos = System.nanoTime() + (-periodNanos);
            }
            owner.reschedule(this);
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
            if (cancelled) {
                return false;
            }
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
