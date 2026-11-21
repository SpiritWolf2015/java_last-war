package com.gzc.just.play.last.war.common.thread;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/** 调度执行的工作项，包装任务与取消钩子并维护活跃计数。 */
public final class WorkItem implements Runnable {
    private final Runnable task;

    private final Runnable cancelHook;

    private final AtomicInteger activeExecutions;

    private final AtomicBoolean finished = new AtomicBoolean(false);

    WorkItem(Runnable task, Runnable cancelHook, AtomicInteger activeExecutions) {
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
