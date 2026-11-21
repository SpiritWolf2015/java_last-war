package com.gzc.just.play.last.war.allinone.robot;

/** 机器人初始化异步任务：把 lambda 改写为具名 Runnable，满足 JVM 热更友好规范 H2。 */
public class RobotInitTask implements Runnable {

    private final AllInOneRobotConfig config;

    /**
     * 构造任务。
     *
     * @param config 机器人集成配置
     */
    public RobotInitTask(AllInOneRobotConfig config) {
        this.config = config;
    }

    @Override
    public void run() {
        config.initializeRobotsSafely();
    }
}
