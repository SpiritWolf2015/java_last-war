package com.gzc.just.play.last.war.common.thread;

/** 调度器 worker 循环任务，替代 start(this::workerLoop) 方法引用（JVM 热更 H2）。 */
public class SchedulerWorkerTask implements Runnable {

    private final VirtualScheduledExecutor host;

    /** 构造任务。 */
    public SchedulerWorkerTask(VirtualScheduledExecutor host) {
        this.host = host;
    }

    @Override
    public void run() {
        host.workerLoop();
    }
}
