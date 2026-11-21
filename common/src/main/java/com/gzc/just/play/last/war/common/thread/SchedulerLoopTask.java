package com.gzc.just.play.last.war.common.thread;

/** 调度器主循环任务，替代 start(this::runLoop) 方法引用（JVM 热更 H2）。 */
public class SchedulerLoopTask implements Runnable {

    private final VirtualScheduledExecutor host;

    /** 构造任务。 */
    public SchedulerLoopTask(VirtualScheduledExecutor host) {
        this.host = host;
    }

    @Override
    public void run() {
        host.runLoop();
    }
}
