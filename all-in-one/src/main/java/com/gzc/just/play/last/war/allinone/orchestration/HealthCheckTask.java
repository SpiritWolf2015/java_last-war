package com.gzc.just.play.last.war.allinone.orchestration;

/** 定期健康检查任务：把方法引用改写为具名 Runnable，满足 JVM 热更友好规范 H2。 */
public class HealthCheckTask implements Runnable {

    private final ServerHealthChecker checker;

    /**
     * 构造任务。
     *
     * @param checker 健康检查器
     */
    public HealthCheckTask(ServerHealthChecker checker) {
        this.checker = checker;
    }

    @Override
    public void run() {
        checker.performHealthCheck();
    }
}
