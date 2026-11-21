package com.gzc.just.play.last.war.allinone.robot;

import java.util.concurrent.ExecutorService;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Configuration;

import com.gzc.just.play.last.war.common.thread.VirtualExecutors;
import com.gzc.just.play.last.war.robotclient.RobotClientManager;
import com.gzc.just.play.last.war.robotclient.RobotClientProperties;

/**
 * All-in-One模式机器人客户端配置和集成
 * 通过配置开关控制是否启动机器人客户端
 */
@Configuration
public class AllInOneRobotConfig implements ApplicationListener<ApplicationReadyEvent> {
    private static final Logger LOGGER = LoggerFactory.getLogger(AllInOneRobotConfig.class);

    @Autowired(required = false)
    private RobotClientManager robotManager;

    @Autowired(required = false)
    private RobotClientProperties robotClientProperties;

    /** 机器人装配专用 executor：线程名为 vt-allinone-robot-N，可在线程 dump 中归因。 */
    private final ExecutorService robotInitExecutor = VirtualExecutors.newVirtualPerTaskExecutor("allinone-robot");

    @Override
    public void onApplicationEvent(ApplicationReadyEvent event) {
        if (robotClientProperties == null || !robotClientProperties.isEnabled()) {
            LOGGER.info("Robot client is disabled, skipping initialization");
            return;
        }

        if (robotManager == null) {
            LOGGER.error("RobotManager bean not found, Robot client cannot start");
            return;
        }

        // 通过 Nacos 的 tcpReady 机制等待依赖服务就绪（替代配置 sleep）
        robotInitExecutor.submit(new RobotInitTask(this));
    }

    /**
     * 初始化机器人并兜底异常，供 {@link RobotInitTask} 调用（替代 lambda）。
     */
    void initializeRobotsSafely() {
        try {
            LOGGER.info("Robot client is enabled, waiting for required services via Nacos...");

            LOGGER.info("Starting RobotManager with config: maxRobots={}, initialCount={}",
                robotClientProperties.getMaxRobots(),
                robotClientProperties.getInitialCount());

            robotManager.initialize();

            // 创建初始机器人
            if (robotClientProperties.getInitialCount() > 0) {
                createInitialRobots();
            }

            LOGGER.info("Robot client integration completed successfully");
        } catch (Throwable t) {
            LOGGER.error("Failed to initialize robot client", t);
        }
    }

    /**
     * 容器销毁时关闭 executor。
     */
    @PreDestroy
    public void shutdownRobotInitExecutor() {
        robotInitExecutor.shutdownNow();
    }

    private void createInitialRobots() {
        try {
            int count = robotClientProperties.getInitialCount();
            long startId = robotClientProperties.getInitialRobotId();

            com.gzc.just.play.last.war.robotclient.RobotClientConfig config =
                new com.gzc.just.play.last.war.robotclient.RobotClientConfig(
                    startId,
                    robotClientProperties.getRobotDefault().getUsernamePrefix(),
                    robotClientProperties.getRobotDefault().getPassword(),
                    robotClientProperties.getRobotDefault().getNicknamePrefix());

            // 设置服务器信息（RobotClientManager 会在初始化阶段通过 Nacos 覆盖为 tcpReady 的实例地址）
            config.setLoginServerHost(robotClientProperties.getLoginServer().getHost());
            config.setLoginServerPort(robotClientProperties.getLoginServer().getPort());
            config.setGateServerHost(robotClientProperties.getGateServer().getHost());
            config.setGateServerPort(robotClientProperties.getGateServer().getPort());

            // 设置其他属性
            config.setSex(robotClientProperties.getRobotDefault().getSex());
            config.setHeaderId(robotClientProperties.getRobotDefault().getHeaderId());
            config.setPlatformId(robotClientProperties.getRobotDefault().getPlatformId());

            robotManager.createRobots(count, config);
        } catch (Exception e) {
            LOGGER.error("Failed to create initial robots", e);
        }
    }
}
