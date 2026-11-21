package com.gzc.just.play.last.war.centralserver.global;

/** 单个定时任务：nextTriggerAt 初值 0 保证首次 tick 立即触发。 */
public final class PeriodicTask {

    final long intervalMillis;

    final Runnable action;

    long nextTriggerAt = 0L;

    PeriodicTask(long intervalMillis, Runnable action) {
        this.intervalMillis = intervalMillis;
        this.action = action;
    }
}
