package com.gzc.just.play.last.war.robotclient.global;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongConsumer;
import java.util.function.LongSupplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 全局心跳探针：把 tick lambda 改写为具名 LongConsumer，并在 owner 线程内按时间判断触发定时任务。
 *
 * <p>替代原 robot-client-scheduler 的 30/60/30s 定时任务与异步重连执行器：所有任务体只在
 * 全局 actor 线程内执行，状态 SHALL NOT 再依赖并发容器 / 原子类 / volatile。
 */
public class RobotGlobalTickProbe implements LongConsumer, LongSupplier {

    private static final Logger LOGGER = LoggerFactory.getLogger(RobotGlobalTickProbe.class);

    /** 仅由全局 actor 线程独占累加的 tick 计数。 */
    private long tickCount;

    /** 注册在 start() 之前完成、只在 actor 线程内遍历的任务表。 */
    private final List<RobotPeriodicTask> tasks = new ArrayList<>();

    @Override
    public void accept(long nowMillis) {
        tickCount++;
        for (RobotPeriodicTask task : tasks) {
            if (nowMillis >= task.getNextTriggerAt()) {
                task.setNextTriggerAt(nowMillis + task.getIntervalMillis());
                try {
                    task.run();
                } catch (Exception e) {
                    LOGGER.error("Error in robot periodic task, task skipped: interval={}",
                        task.getIntervalMillis(), e);
                }
            }
        }
    }

    /** 注册按固定间隔触发的任务，首次 tick 立即触发。 */
    public void register(long intervalMillis, Runnable action) {
        if (intervalMillis <= 0L) {
            throw new IllegalArgumentException("periodic task interval must be positive");
        }
        tasks.add(new RobotPeriodicTask(intervalMillis, action));
        LOGGER.info("Registered robot periodic task: intervalMillis={}", intervalMillis);
    }

    /** 查询已注册任务数。 */
    public int getPeriodicTaskCount() {
        return tasks.size();
    }

    /** 在 owner 线程内读取累计 tick 计数。 */
    @Override
    public long getAsLong() {
        return tickCount;
    }
}
