package com.gzc.just.play.last.war.balanceserver;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.balanceserver.bootstrap.BalanceRuntimeBootstrap;
import com.gzc.just.play.last.war.balanceserver.bootstrap.BalanceRuntimeComponent;
import com.gzc.just.play.last.war.balanceserver.bootstrap.BalanceShutdownTask;
import com.gzc.just.play.last.war.common.config.DeploymentMode;
import com.gzc.just.play.last.war.common.config.ServerConfig;
import com.gzc.just.play.last.war.common.config.ServerStartup;
import com.gzc.just.play.last.war.common.config.StartupComponent;

/**
 * BalanceServer 独立部署入口（手写 {@code main()}，无 Spring Boot 启动壳）。
 *
 * <p>启动链路：读 {@code ServerConfig.xml} → 解析部署形态 → {@link BalanceRuntimeBootstrap}
 * 完成完整对象图装配与网络监听 → 注册 shutdown hook 逆序关闭。
 */
public class BalanceServerApplication {

    private static final Logger LOGGER = LoggerFactory.getLogger(BalanceServerApplication.class);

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
        LOGGER.info("Starting BalanceServer with Virtual Thread Framework...");
        try {
            DeploymentMode mode = startupComponent.deploymentModeFactory().resolveMode(args);
            ServerConfig config = startupComponent.serverConfigXml().load();
            LOGGER.info("BalanceServer config loaded, keys={}, mode={}", config.getValues().size(), mode);
            BalanceRuntimeBootstrap bootstrap = BalanceRuntimeComponent.create().balanceRuntimeBootstrap();
            bootstrap.start(config, mode);
            Runtime.getRuntime().addShutdownHook(
                Thread.ofVirtual().name("BalanceServer-shutdown").unstarted(new BalanceShutdownTask(bootstrap)));
            LOGGER.info("BalanceServerApplication started successfully (mode={})", mode);
        } catch (Exception e) {
            LOGGER.error("Failed to start BalanceServer Application", e);
            System.exit(1);
        }
    }
}
