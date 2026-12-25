package com.gzc.just.play.last.war.centralserver.global;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.LongSupplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * tick 分发状态：构造期与基类 tickAction 绑定，避免 {@code super(...)} 参数引用 this。
 * 只在 actor 线程内被 onTick 读写，注册任务在 start() 之前完成，普通 ArrayList 即可。
 */
public final class TickState implements LongSupplier {
    private static final Logger LOGGER = LoggerFactory.getLogger(TickState.class);

    private long tickCount = 0L;

    final List<PeriodicTask> tasks = new ArrayList<>();

    void onTick(long nowMillis) {
        tickCount++;
        for (PeriodicTask task : tasks) {
            if (nowMillis >= task.nextTriggerAt) {
                task.nextTriggerAt = nowMillis + task.intervalMillis;
                try {
                    task.action.run();
                } catch (Exception e) {
                    LOGGER.error("Error in central periodic task, task skipped: interval={}",
                        task.intervalMillis, e);
                }
            }
        }
    }

    void register(long intervalMillis, Runnable action) {
        if (intervalMillis <= 0L) {
            throw new IllegalArgumentException("periodic task interval must be positive");
        }
        tasks.add(new PeriodicTask(intervalMillis, Objects.requireNonNull(action, "task")));
        LOGGER.info("Registered central periodic task: intervalMillis={}", intervalMillis);
    }

    /** 在 owner 线程内读取累计 tick 计数。 */
    @Override
    public long getAsLong() {
        return tickCount;
    }

    int getPeriodicTaskCount() {
        return tasks.size();
    }
}
