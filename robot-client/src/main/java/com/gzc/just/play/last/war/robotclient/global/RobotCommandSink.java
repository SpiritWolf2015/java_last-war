package com.gzc.just.play.last.war.robotclient.global;

/**
 * 进程级单 owner 命令通道窄接口：业务 service 只依赖本接口，SHALL NOT 依赖上层契约实现类。
 */
public interface RobotCommandSink {

    /**
     * 注册一个按固定间隔触发的定时任务，由 owner 线程按时间判断触发。
     *
     * @param intervalMillis 触发间隔（毫秒）
     * @param task 在 owner 线程内执行的具名任务
     */
    void registerPeriodicTask(long intervalMillis, Runnable task);
}
