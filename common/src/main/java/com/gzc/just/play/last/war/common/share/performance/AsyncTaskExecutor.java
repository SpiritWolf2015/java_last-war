package com.gzc.just.play.last.war.common.share.performance;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import com.gzc.just.play.last.war.common.thread.VirtualExecutors;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * 异步任务执行器
 * 基于虚拟线程提供高性能的异步执行能力
 */
@Component
public class AsyncTaskExecutor {

    private static final Logger log = LoggerFactory.getLogger(AsyncTaskExecutor.class);

    private final PerformanceMonitor performanceMonitor;
    private final VirtualThreadManager virtualThreadManager;
    
    // 专用执行器
    private final ExecutorService ioExecutor = VirtualExecutors.newVirtualPerTaskExecutor("async-io");
    private final ExecutorService cpuExecutor = VirtualExecutors.newVirtualPerTaskExecutor("async-cpu");
    
    public AsyncTaskExecutor(PerformanceMonitor performanceMonitor, VirtualThreadManager virtualThreadManager) {
        this.performanceMonitor = performanceMonitor;
        this.virtualThreadManager = virtualThreadManager;
    }
    
    /**
     * 执行 IO 密集型任务
     */
    public <T> CompletableFuture<T> executeIoTask(Supplier<T> task) {
        performanceMonitor.incrementCounter("io_tasks");
        
        return CompletableFuture.supplyAsync(() -> {
            long startTime = System.currentTimeMillis();
            try {
                T result = task.get();
                performanceMonitor.recordTimer("io_task", System.currentTimeMillis() - startTime);
                return result;
            } catch (Exception e) {
                performanceMonitor.recordError();
                throw e;
            }
        }, ioExecutor);
    }
    
    /**
     * 执行 CPU 密集型任务
     */
    public <T> CompletableFuture<T> executeCpuTask(Supplier<T> task) {
        performanceMonitor.incrementCounter("cpu_tasks");
        
        return CompletableFuture.supplyAsync(() -> {
            long startTime = System.currentTimeMillis();
            try {
                T result = task.get();
                performanceMonitor.recordTimer("cpu_task", System.currentTimeMillis() - startTime);
                return result;
            } catch (Exception e) {
                performanceMonitor.recordError();
                throw e;
            }
        }, cpuExecutor);
    }
    
    /**
     * 执行延迟任务
     */
    public CompletableFuture<Void> executeDelayed(Runnable task, long delay, TimeUnit unit) {
        return CompletableFuture.runAsync(() -> {
            try {
                unit.sleep(delay);
                task.run();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.warn("Delayed task interrupted", e);
            }
        }, ioExecutor);
    }
    
    /**
     * 执行周期任务（限定执行次数）
     */
    public CompletableFuture<Void> executePeriodic(Runnable task, long initialDelay, long period, TimeUnit unit, int cycles) {
        return CompletableFuture.runAsync(() -> {
            try {
                unit.sleep(initialDelay);
                
                for (int i = 0; i < cycles; i++) {
                    long startTime = System.currentTimeMillis();
                    task.run();
                    long elapsed = System.currentTimeMillis() - startTime;
                    
                    if (i < cycles - 1) { // 非最后一轮
                        long sleepTime = unit.toMillis(period) - elapsed;
                        if (sleepTime > 0) {
                            unit.sleep(sleepTime);
                        }
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.warn("Periodic task interrupted", e);
            }
        }, ioExecutor);
    }
    
    /**
     * 创建任务链
     */
    public CompletableFuture<Void> createTaskChain(Runnable... tasks) {
        if (tasks == null || tasks.length == 0) {
            return CompletableFuture.completedFuture(null);
        }
        
        CompletableFuture<Void> result = CompletableFuture.completedFuture(null);
        
        for (Runnable task : tasks) {
            result = result.thenRunAsync(task, ioExecutor);
        }
        
        return result;
    }
    
    /**
     * 创建任务组合（全部任务完成才算完成）
     */
    public CompletableFuture<Void> combineAllTasks(Runnable... tasks) {
        if (tasks == null || tasks.length == 0) {
            return CompletableFuture.completedFuture(null);
        }
        
        CompletableFuture<?>[] futures = new CompletableFuture[tasks.length];
        for (int i = 0; i < tasks.length; i++) {
            futures[i] = CompletableFuture.runAsync(tasks[i], ioExecutor);
        }
        
        return CompletableFuture.allOf(futures);
    }
    
    /**
     * 创建任务组合（任一任务完成即算完成）
     */
    public CompletableFuture<Void> combineAnyTask(Runnable... tasks) {
        if (tasks == null || tasks.length == 0) {
            return CompletableFuture.completedFuture(null);
        }
        
        CompletableFuture<?>[] futures = new CompletableFuture[tasks.length];
        for (int i = 0; i < tasks.length; i++) {
            futures[i] = CompletableFuture.runAsync(tasks[i], ioExecutor);
        }
        
        return CompletableFuture.anyOf(futures).thenRun(() -> {});
    }
    
    /**
     * 带重试的任务执行
     */
    public <T> CompletableFuture<T> executeWithRetry(Supplier<T> task, int maxRetries) {
        return virtualThreadManager.retry(task, maxRetries);
    }
    
    /**
     * 带超时的任务执行
     */
    public <T> CompletableFuture<T> executeWithTimeout(Supplier<T> task, long timeout, TimeUnit unit) {
        return virtualThreadManager.supplyAsyncWithTimeout(task, timeout, unit);
    }
    
    /**
     * 带回调与异常处理的任务执行
     */
    public <T> CompletableFuture<T> executeWithCallbacks(
            Supplier<T> task, 
            Runnable onSuccess, 
            Runnable onError) {
        
        return virtualThreadManager.supplyAsync(task)
            .whenComplete((result, error) -> {
                if (error == null) {
                    if (onSuccess != null) {
                        onSuccess.run();
                    }
                } else {
                    if (onError != null) {
                        onError.run();
                    }
                }
            });
    }
    
    /**
     * 并行处理集合
     */
    public <T> CompletableFuture<Void> processInParallel(
            Iterable<T> items, 
            java.util.function.Consumer<T> processor, 
            int concurrency) {
        
        return CompletableFuture.runAsync(() -> {
            java.util.concurrent.Semaphore semaphore = new java.util.concurrent.Semaphore(concurrency);
            java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
            
            for (T item : items) {
                try {
                    semaphore.acquire();
                    CompletableFuture.runAsync(() -> {
                        try {
                            processor.accept(item);
                        } finally {
                            semaphore.release();
                        }
                    }, ioExecutor)
                    .whenComplete((result, error) -> {
                        if (error != null) {
                            log.error("Error processing item", error);
                        }
                    });
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
            
            // 等待所有任务完成
            while (semaphore.availablePermits() < concurrency) {
                try {
                    Thread.sleep(10);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }, ioExecutor);
    }
    
    /**
     * 关闭执行器
     */
    @PreDestroy
    public void shutdown() {
        ioExecutor.shutdown();
        cpuExecutor.shutdown();
        
        try {
            if (!ioExecutor.awaitTermination(10, TimeUnit.SECONDS)) {
                ioExecutor.shutdownNow();
            }
            
            if (!cpuExecutor.awaitTermination(10, TimeUnit.SECONDS)) {
                cpuExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            ioExecutor.shutdownNow();
            cpuExecutor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}