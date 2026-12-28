package com.gzc.just.play.last.war.robotclient;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.config.DeploymentMode;
import com.gzc.just.play.last.war.common.config.ServerConfig;
import com.gzc.just.play.last.war.common.config.ServerStartup;
import com.gzc.just.play.last.war.common.config.StartupComponent;
import com.gzc.just.play.last.war.robotclient.bootstrap.RobotRuntimeBootstrap;
import com.gzc.just.play.last.war.robotclient.bootstrap.RobotRuntimeComponent;

/**
 * RobotClient 独立部署入口（手写 {@code main()}，无 Spring Boot 启动壳）。
 *
 * <p>启动链路：读 {@code ServerConfig.xml} → 解析部署形态 → {@link RobotRuntimeBootstrap}
 * 完成完整对象图装配与消息注册 → 按 {@code auto-connect} 开关决定是否真连外部服务 →
 * 注册 shutdown hook 逆序关闭。
 */
public class RobotClientApplication {

    private static final Logger LOGGER = LoggerFactory.getLogger(RobotClientApplication.class);

    /**
     * 进程入口。
     *
     * @param args 启动参数，可含 {@code --mode=ALL_IN_ONE|CLUSTER} 或 {@code --help} / {@code --version}
     */
    public static void main(String[] args) {
        StartupComponent startupComponent = StartupComponent.create();
        ServerStartup startup = startupComponent.serverStartup();
        if (startup.handleHelpAndVersion(args)) {
            return;
        }
        LOGGER.info("Starting Robot Client Application...");
        try {
            DeploymentMode mode = startupComponent.deploymentModeFactory().resolveMode(args);
            ServerConfig config = startupComponent.serverConfigXml().load();
            LOGGER.info("RobotClient config loaded, keys={}, mode={}", config.getValues().size(), mode);
            RobotRuntimeBootstrap bootstrap = RobotRuntimeComponent.create().robotRuntimeBootstrap();
            bootstrap.start(config, mode);
            Runtime.getRuntime().addShutdownHook(
                Thread.ofVirtual().name("robot-client-shutdown").unstarted(new RobotShutdownHook(bootstrap)));
            LOGGER.info("RobotClientApplication started successfully (mode={})", mode);
        } catch (Exception e) {
            LOGGER.error("Failed to start Robot Client Application", e);
            System.exit(1);
        }
    }
}
