package com.gzc.just.play.last.war.common.thread;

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
}
