package com.gzc.just.play.last.war.robotclient;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** JVM 关闭钩子任务：把关闭钩子的 lambda 改写为具名 Runnable。 */
public class RobotShutdownHook implements Runnable {

    private static final Logger LOGGER = LoggerFactory.getLogger(RobotShutdownHook.class);

    private final RobotClientManager robotManager;

    /**
     * 构造关闭钩子。
     *
     * @param robotManager 机器人客户端管理器
     */
    public RobotShutdownHook(RobotClientManager robotManager) {
        this.robotManager = robotManager;
    }

    @Override
    public void run() {
        LOGGER.info("Shutting down robot client application...");
        robotManager.cleanup();
        LOGGER.info("Robot client application shutdown completed");
    }
}
