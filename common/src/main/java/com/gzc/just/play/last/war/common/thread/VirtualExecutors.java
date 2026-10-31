package com.gzc.just.play.last.war.common.thread;

import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;

/**
 * 虚拟线程基础设施入口：统一创建“虚拟线程版本”的 Executor / ScheduledExecutor。
 *
 * <p>约束：工程代码不创建自定义平台线程池（允许 JVM carrier）。
 */
public final class VirtualExecutors {

    private VirtualExecutors() {
    }

    public static ExecutorService newVirtualPerTaskExecutor(String namePrefix) {
        final String tmp = "vt";
        String prefix = (namePrefix == null || namePrefix.isBlank()) ? tmp : (tmp + "-" + namePrefix);
        ThreadFactory factory = Thread.ofVirtual().name(prefix + "-", 0).factory();
        return Executors.newThreadPerTaskExecutor(factory);
    }

    public static ScheduledExecutorService newVirtualScheduledExecutor(String name) {
        // 默认使用“串行执行”语义：更接近 JDK 单线程 ScheduledExecutorService，适合有状态定时任务
        return new VirtualScheduledExecutor(name);
    }

    /**
     * @param spawnVirtualThreadPerExecution true: 每次触发新虚拟线程执行（可能并发）；false: 单 worker 虚拟线程串行执行
     */
    public static ScheduledExecutorService newVirtualScheduledExecutor(String name,
        boolean spawnVirtualThreadPerExecution) {
        return new VirtualScheduledExecutor(name, spawnVirtualThreadPerExecution);
    }

    public static ExecutorService newVirtualFixedExecutor(int parallelism, String namePrefix) {
        if (parallelism <= 0) {
            throw new IllegalArgumentException("parallelism must be > 0");
        }
        final String tmp = "vt-fixed";
        String prefix = (namePrefix == null || namePrefix.isBlank()) ? tmp : (tmp + "-" + namePrefix);
        return new VirtualFixedExecutor(parallelism, prefix);
    }

    /**
     * 固定并发度的虚拟线程 Executor：N 个虚拟 worker 从队列消费任务。
     *
     * <p>用途：替代 newFixedThreadPool(...)，提供类似“固定工人数 + 队列”的语义。
     */
    private static final class VirtualFixedExecutor extends java.util.concurrent.AbstractExecutorService {
        private final java.util.concurrent.BlockingQueue<Runnable> queue =
            new java.util.concurrent.LinkedBlockingQueue<>();

        private final java.util.concurrent.atomic.AtomicBoolean shutdown =
            new java.util.concurrent.atomic.AtomicBoolean(false);

        private final java.util.concurrent.CountDownLatch terminated;

        VirtualFixedExecutor(int parallelism, String namePrefix) {
            Objects.requireNonNull(namePrefix, "namePrefix");
            this.terminated = new java.util.concurrent.CountDownLatch(parallelism);

            for (int i = 0; i < parallelism; i++) {
                int idx = i;
                Thread.ofVirtual().name(namePrefix + "-worker-" + idx).start(() -> workerLoop());
            }
        }

        private void workerLoop() {
            try {
                while (true) {
                    if (shutdown.get() && queue.isEmpty()) {
                        return;
                    }
                    Runnable task;
                    try {
                        task =
                            shutdown.get() ? queue.poll(200, java.util.concurrent.TimeUnit.MILLISECONDS) : queue.take();
                    } catch (InterruptedException e) {
                        continue;
                    }
                    if (task == null) {
                        continue;
                    }
                    try {
                        task.run();
                    } catch (Throwable ignore) {
                        // ExecutorService 约定：任务异常在这里吞掉（submit() 返回的 Future 会捕获异常）
                    }
                }
            } finally {
                terminated.countDown();
            }
        }

        @Override
        public void shutdown() {
            shutdown.set(true);
        }

        @Override
        public java.util.List<Runnable> shutdownNow() {
            shutdown();
            java.util.List<Runnable> drained = new java.util.ArrayList<>();
            queue.drainTo(drained);
            return drained;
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
        public boolean awaitTermination(long timeout, java.util.concurrent.TimeUnit unit) throws InterruptedException {
            return terminated.await(timeout, unit);
        }

        @Override
        public void execute(Runnable command) {
            Objects.requireNonNull(command, "command");
            if (shutdown.get()) {
                throw new java.util.concurrent.RejectedExecutionException("Executor already shutdown");
            }
            queue.offer(command);
        }
    }
}
