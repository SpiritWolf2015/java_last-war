package com.gzc.just.play.last.war.centralserver.global;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * tick 分发状态：构造期与基类 tickAction 绑定，避免 {@code super(...)} 参数引用 this。
 * 只在 actor 线程内被 onTick 读写，注册列表用 CopyOnWriteArrayList 保证启动期注册的可见性。
 */
public final class TickState {
    private static final Logger LOGGER = LoggerFactory.getLogger(TickState.class);

    final AtomicLong tickCount = new AtomicLong();

    final List<PeriodicTask> tasks = new CopyOnWriteArrayList<>();

    void onTick(long nowMillis) {
        tickCount.incrementAndGet();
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

    long getTickCount() {
        return tickCount.get();
    }

    int getPeriodicTaskCount() {
        return tasks.size();
    }
}
