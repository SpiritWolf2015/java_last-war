package com.gzc.just.play.last.war.common.thread;

/** 固定并发度 Executor 的 worker 循环任务，替代 () -&gt; workerLoop() lambda（JVM 热更 H2）。 */
public class FixedExecutorWorkerTask implements Runnable {

    private final VirtualFixedExecutor executor;

    /** 构造任务。 */
    public FixedExecutorWorkerTask(VirtualFixedExecutor executor) {
        this.executor = executor;
    }

    @Override
    public void run() {
        executor.workerLoop();
    }
}
