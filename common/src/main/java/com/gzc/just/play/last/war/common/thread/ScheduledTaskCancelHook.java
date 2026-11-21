package com.gzc.just.play.last.war.common.thread;

/** 周期任务取消钩子，替代 () -&gt; st.cancel(false) lambda（JVM 热更 H2）。 */
public class ScheduledTaskCancelHook implements Runnable {

    private final ScheduledTask<?> task;

    /** 构造钩子。 */
    public ScheduledTaskCancelHook(ScheduledTask<?> task) {
        this.task = task;
    }

    @Override
    public void run() {
        task.cancel(false);
    }
}
