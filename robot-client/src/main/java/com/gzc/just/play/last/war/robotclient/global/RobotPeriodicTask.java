package com.gzc.just.play.last.war.robotclient.global;

import java.util.Objects;

/**
 * 定时任务载体：由全局 actor 线程独占读写，注册在 start() 之前完成，普通字段即可。
 */
public class RobotPeriodicTask {

    private final long intervalMillis;

    private final Runnable action;

    private long nextTriggerAt;

    /** 构造定时任务（首次 tick 立即触发）。 */
    public RobotPeriodicTask(long intervalMillis, Runnable action) {
        this.intervalMillis = intervalMillis;
        this.action = Objects.requireNonNull(action, "action");
        this.nextTriggerAt = 0L;
    }

    /** 获取触发间隔（毫秒）。 */
    public long getIntervalMillis() {
        return intervalMillis;
    }

    /** 获取下次触发时间。 */
    public long getNextTriggerAt() {
        return nextTriggerAt;
    }

    /** 设置下次触发时间。 */
    public void setNextTriggerAt(long nextTriggerAt) {
        this.nextTriggerAt = nextTriggerAt;
    }

    /** 在 owner 线程内执行任务体。 */
    public void run() {
        action.run();
    }
}
