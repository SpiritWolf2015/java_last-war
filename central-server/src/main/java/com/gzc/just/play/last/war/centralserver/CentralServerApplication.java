package com.gzc.just.play.last.war.centralserver;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.centralserver.bootstrap.CentralRuntimeBootstrap;
import com.gzc.just.play.last.war.centralserver.bootstrap.CentralShutdownTask;
import com.gzc.just.play.last.war.centralserver.config.CentralRuntimeComponent;
import com.gzc.just.play.last.war.common.config.DeploymentMode;
import com.gzc.just.play.last.war.common.config.ServerConfig;
import com.gzc.just.play.last.war.common.config.ServerStartup;
import com.gzc.just.play.last.war.common.config.StartupComponent;

/**
 * CentralServer 独立部署入口（手写 {@code main()}，无 Spring Boot 启动壳）。
 *
 * <p>启动链路：读 {@code ServerConfig.xml} → 解析部署形态 → {@link CentralRuntimeBootstrap}
 * 完成完整对象图装配与双端口网络监听 → 注册 shutdown hook 逆序关闭。
 */
public class CentralServerApplication {

    private static final Logger LOGGER = LoggerFactory.getLogger(CentralServerApplication.class);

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
        LOGGER.info("Starting CentralServer with Virtual Thread Framework...");
        try {
            DeploymentMode mode = startupComponent.deploymentModeFactory().resolveMode(args);
            ServerConfig config = startupComponent.serverConfigXml().load();
            LOGGER.info("CentralServer config loaded, keys={}, mode={}", config.getValues().size(), mode);
            CentralRuntimeBootstrap bootstrap = CentralRuntimeComponent.create().centralRuntimeBootstrap();
            bootstrap.start(config, mode);
            Runtime.getRuntime().addShutdownHook(
                Thread.ofVirtual().name("CentralServer-shutdown").unstarted(new CentralShutdownTask(bootstrap)));
            LOGGER.info("CentralServerApplication started successfully (mode={})", mode);
        } catch (Exception e) {
            LOGGER.error("Failed to start CentralServer Application", e);
            System.exit(1);
        }
    }
}
