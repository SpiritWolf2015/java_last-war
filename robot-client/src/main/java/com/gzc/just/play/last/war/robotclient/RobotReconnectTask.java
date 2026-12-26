package com.gzc.just.play.last.war.robotclient;

/**
 * 机器人重连定时驱动任务：由全局 actor 的 tick 在 owner 线程内按时间判断触发。
 *
 * <p>替代原「异步执行器 + Thread.sleep + AtomicBoolean 进行标记」，SHALL NOT 阻塞单线程命令队列。
 */
public class RobotReconnectTask implements Runnable {

    private final RobotClientManager manager;

    /** 构造重连驱动任务。 */
    public RobotReconnectTask(RobotClientManager manager) {
        this.manager = manager;
    }

    @Override
    public void run() {
        manager.runDueReconnects(System.currentTimeMillis());
    }
}
