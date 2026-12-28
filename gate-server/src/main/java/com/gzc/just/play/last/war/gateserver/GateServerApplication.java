package com.gzc.just.play.last.war.gateserver;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.config.DeploymentMode;
import com.gzc.just.play.last.war.common.config.ServerConfig;
import com.gzc.just.play.last.war.common.config.ServerStartup;
import com.gzc.just.play.last.war.common.config.StartupComponent;
import com.gzc.just.play.last.war.gateserver.bootstrap.GateRuntimeBootstrap;
import com.gzc.just.play.last.war.gateserver.bootstrap.GateRuntimeComponent;
import com.gzc.just.play.last.war.gateserver.bootstrap.GateShutdownTask;

/**
 * GateServer 独立部署入口（手写 {@code main()}，无 Spring Boot 启动壳）。
 *
 * <p>启动链路：读 {@code ServerConfig.xml} → 解析部署形态 → {@link GateRuntimeBootstrap}
 * 完成完整对象图装配与网络监听 → 注册 shutdown hook 逆序关闭。
 */
public class GateServerApplication {

    private static final Logger LOGGER = LoggerFactory.getLogger(GateServerApplication.class);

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
        LOGGER.info("Starting GateServer with Virtual Thread Framework...");
        try {
            DeploymentMode mode = startupComponent.deploymentModeFactory().resolveMode(args);
            ServerConfig config = startupComponent.serverConfigXml().load();
            LOGGER.info("GateServer config loaded, keys={}, mode={}", config.getValues().size(), mode);
            GateRuntimeBootstrap bootstrap = GateRuntimeComponent.create().gateRuntimeBootstrap();
            bootstrap.start(config, mode);
            Runtime.getRuntime().addShutdownHook(
                Thread.ofVirtual().name("GateServer-shutdown").unstarted(new GateShutdownTask(bootstrap)));
            LOGGER.info("GateServerApplication started successfully (mode={})", mode);
        } catch (Exception e) {
            LOGGER.error("Failed to start GateServer Application", e);
            System.exit(1);
        }
    }
}
