package com.gzc.just.play.last.war.common.actor;

/** 全局 actor 主循环任务，替代 submit(this::runLoop) 方法引用（JVM 热更 H2）。 */
public class GlobalActorLoopTask implements Runnable {

    private final ProcessGlobalActorRuntime host;

    /** 构造任务。 */
    public GlobalActorLoopTask(ProcessGlobalActorRuntime host) {
        this.host = host;
    }

    @Override
    public void run() {
        host.runLoop();
    }
}
