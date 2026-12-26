package com.gzc.just.play.last.war.robotclient.global;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/**
 * 定时任务注册命令：把跨线程的注册写收口到全局 actor 线程内执行。
 */
public class RegisterPeriodicTaskCommand implements ProcessGlobalCommand {

    private final RobotGlobalTickProbe probe;

    private final long intervalMillis;

    private final Runnable task;

    /** 构造注册命令。 */
    public RegisterPeriodicTaskCommand(RobotGlobalTickProbe probe, long intervalMillis, Runnable task) {
        this.probe = probe;
        this.intervalMillis = intervalMillis;
        this.task = task;
    }

    @Override
    public void execute() {
        probe.register(intervalMillis, task);
    }
}
