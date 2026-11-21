package com.gzc.just.play.last.war.common.thread;

import java.util.concurrent.atomic.AtomicInteger;

/** 触发执行任务，替代 Thread.startVirtualThread 的 lambda（JVM 热更 H2）。 */
public class DispatchExecutionTask implements Runnable {

    private final Runnable runnable;

    private final AtomicInteger activeExecutions;

    /** 构造任务。 */
    public DispatchExecutionTask(Runnable runnable, AtomicInteger activeExecutions) {
        this.runnable = runnable;
        this.activeExecutions = activeExecutions;
    }

    @Override
    public void run() {
        try {
            runnable.run();
        } finally {
            activeExecutions.decrementAndGet();
        }
    }
}
