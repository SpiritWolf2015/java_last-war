package com.gzc.just.play.last.war.common.thread;

import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Delayed;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** 可调度的延迟任务，实现 ScheduledFuture 与 Delayed。 */
public final class ScheduledTask<V> implements Runnable, ScheduledFuture<V>, Delayed {
    private final VirtualScheduledExecutor owner;

    private final Callable<V> callable;

    // >0 表示 fixed-rate，<0 表示 fixed-delay，0 表示一次性任务
    private final long periodNanos;

    /** 下次到期时间：调度线程推进、取消线程读取，属跨线程发布，保留 volatile。 */
    private volatile long deadlineNanos;

    // 仅一次性任务使用
    private final CompletableFuture<V> oneShotResult;

    // 仅周期任务使用
    private final CountDownLatch periodicDone;

    /** 取消标志：调用方线程置位、调度线程读取，属跨线程发布，保留 volatile。 */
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

    static ScheduledTask<?> fixedRate(Runnable runnable, long firstDeadlineNanos, long periodNanos,
        VirtualScheduledExecutor owner) {
        Callable<Object> c = java.util.concurrent.Executors.callable(runnable, null);
        return new ScheduledTask<>(owner, c, firstDeadlineNanos, Math.max(1L, periodNanos), null,
            new CountDownLatch(1));
    }

    static ScheduledTask<?> fixedDelay(Runnable runnable, long firstDeadlineNanos, long delayNanos,
        VirtualScheduledExecutor owner) {
        Callable<Object> c = java.util.concurrent.Executors.callable(runnable, null);
        return new ScheduledTask<>(owner, c, firstDeadlineNanos, -Math.max(1L, delayNanos), null,
            new CountDownLatch(1));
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
            // 一次性任务
            try {
                V v = callable.call();
                oneShotResult.complete(v);
            } catch (Throwable t) {
                oneShotResult.completeExceptionally(t);
            }
            return;
        }

        // 周期任务
        try {
            callable.call();
        } catch (Throwable t) {
            // 周期任务：任何异常都会取消后续执行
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
            // fixed-rate：基于上一次的计划执行时间
            deadlineNanos = deadlineNanos + periodNanos;
        } else {
            // fixed-delay：基于本次执行完成的时间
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
        // 周期任务：永远不会正常完成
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
