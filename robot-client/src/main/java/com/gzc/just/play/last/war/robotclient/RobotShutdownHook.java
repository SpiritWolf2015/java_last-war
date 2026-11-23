package com.gzc.just.play.last.war.robotclient;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.robotclient.bootstrap.RobotRuntimeBootstrap;

/** JVM 关闭钩子任务：具名 {@link Runnable}，逆序关闭机器人客户端运行时装配。 */
public class RobotShutdownHook implements Runnable {

    private static final Logger LOGGER = LoggerFactory.getLogger(RobotShutdownHook.class);

    private final RobotRuntimeBootstrap bootstrap;

    /**
     * 构造关闭钩子。
     *
     * @param bootstrap 待关闭的运行时装配入口
     */
    public RobotShutdownHook(RobotRuntimeBootstrap bootstrap) {
        this.bootstrap = bootstrap;
    }

    @Override
    public void run() {
        LOGGER.info("Shutting down robot client application...");
        bootstrap.close();
        LOGGER.info("Robot client application shutdown completed");
    }
}
