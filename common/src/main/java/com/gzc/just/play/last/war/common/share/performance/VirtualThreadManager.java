package com.gzc.just.play.last.war.common.share.performance;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.common.thread.VirtualExecutors;

/**
 * 虚拟线程管理器
 * 负责虚拟线程与任务执行的管理
 */
@Component
public class VirtualThreadManager {

    private static final Logger LOGGER = LoggerFactory.getLogger(VirtualThreadManager.class);

    private final PerformanceMonitor performanceMonitor;

    // 虚拟线程执行器
    private final ExecutorService virtualThreadExecutor = VirtualExecutors.newVirtualPerTaskExecutor("virtual-thread-manager");

    // 统计信息
    private final AtomicLong createdThreads = new AtomicLong(0);
    private final AtomicLong activeThreads = new AtomicLong(0);
    private final AtomicLong completedTasks = new AtomicLong(0);

    public VirtualThreadManager(PerformanceMonitor performanceMonitor) {
        this.performanceMonitor = performanceMonitor;
    }

    /**
     * 异步执行任务
     */
    public CompletableFuture<Void> runAsync(Runnable task) {
        return CompletableFuture.runAsync(wrapTask(task, false), virtualThreadExecutor);
    }

    /**
     * 异步执行任务并返回结果
     */
    public <T> CompletableFuture<T> supplyAsync(Supplier<T> task) {
        return CompletableFuture.supplyAsync(wrapTask(task, false), virtualThreadExecutor);
    }

    /**
     * 重试任务
     */
    public <T> CompletableFuture<T> retry(Supplier<T> task, int maxRetries) {
        return retry(task, maxRetries, 1000);
    }

    /**
     * 带延迟的重试任务
     */
    public <T> CompletableFuture<T> retry(Supplier<T> task, int maxRetries, long delayMs) {
        CompletableFuture<T> future = new CompletableFuture<>();

        retryTask(task, future, 0, maxRetries, delayMs);

        return future;
    }

    /**
     * 内部重试方法
     */
    private <T> void retryTask(Supplier<T> task, CompletableFuture<T> future,
                               int attempt, int maxRetries, long delayMs) {
        if (attempt >= maxRetries) {
            future.completeExceptionally(new RuntimeException("Max retries exceeded"));
            return;
        }

        CompletableFuture.supplyAsync(wrapTask(task, true), virtualThreadExecutor)
            .whenComplete((result, ex) -> {
                if (ex == null) {
                    future.complete(result);
                } else {
                    // 延迟后重试
                    CompletableFuture.delayedExecutor(delayMs, TimeUnit.MILLISECONDS)
                        .execute(() -> retryTask(task, future, attempt + 1, maxRetries, delayMs));
                }
            });
    }

    /**
     * 带超时地执行任务
     */
    public <T> CompletableFuture<T> supplyAsyncWithTimeout(Supplier<T> task, long timeout, TimeUnit unit) {
        CompletableFuture<T> taskFuture = CompletableFuture.supplyAsync(wrapTask(task, false), virtualThreadExecutor);
        CompletableFuture<T> timeoutFuture = CompletableFuture.supplyAsync(() -> {
            throw new CompletionException(new TimeoutException("Task timed out after " + timeout + " " + unit));
        }, CompletableFuture.delayedExecutor(timeout, unit));

        return taskFuture.applyToEither(timeoutFuture, result -> result)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        taskFuture.cancel(true);
                    }
                });
    }

    /**
     * 包装任务以附加监控
     */
    private Runnable wrapTask(Runnable task, boolean isRetry) {
        createdThreads.incrementAndGet();
        activeThreads.incrementAndGet();

        return () -> {
            try {
                task.run();
                completedTasks.incrementAndGet();
            } finally {
                activeThreads.decrementAndGet();
            }
        };
    }

    /**
     * 包装任务以附加监控
     */
    private <T> Supplier<T> wrapTask(Supplier<T> task, boolean isRetry) {
        createdThreads.incrementAndGet();
        activeThreads.incrementAndGet();

        return () -> {
            try {
                T result = task.get();
                completedTasks.incrementAndGet();
                return result;
            } finally {
                activeThreads.decrementAndGet();
            }
        };
    }

    /**
     * 获取统计信息
     */
    public ThreadStats getStats() {
        ThreadStats stats = new ThreadStats();
        stats.setCreatedThreads(createdThreads.get());
        stats.setActiveThreads(activeThreads.get());
        stats.setCompletedTasks(completedTasks.get());
        return stats;
    }

    /**
     * 关闭
     */
    @PreDestroy
    public void shutdown() {
        virtualThreadExecutor.shutdown();
        try {
            if (!virtualThreadExecutor.awaitTermination(10, TimeUnit.SECONDS)) {
                virtualThreadExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            virtualThreadExecutor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    /**
     * 线程统计信息类
     */
    public static class ThreadStats {
        private long createdThreads;
        private long activeThreads;
        private long completedTasks;

        public long getCreatedThreads() {
            return createdThreads;
        }

        public void setCreatedThreads(long createdThreads) {
            this.createdThreads = createdThreads;
        }

        public long getActiveThreads() {
            return activeThreads;
        }

        public void setActiveThreads(long activeThreads) {
            this.activeThreads = activeThreads;
        }

        public long getCompletedTasks() {
            return completedTasks;
        }

        public void setCompletedTasks(long completedTasks) {
            this.completedTasks = completedTasks;
        }
    }
}
