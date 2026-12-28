package com.gzc.just.play.last.war.allinone;

import java.io.File;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.allinone.bootstrap.AllInOneRuntimeBootstrap;
import com.gzc.just.play.last.war.allinone.bootstrap.AllInOneRuntimeComponent;
import com.gzc.just.play.last.war.allinone.bootstrap.AllInOneShutdownTask;
import com.gzc.just.play.last.war.common.config.DeploymentMode;
import com.gzc.just.play.last.war.common.config.ServerConfig;
import com.gzc.just.play.last.war.common.config.ServerStartup;
import com.gzc.just.play.last.war.common.config.StartupComponent;

/**
 * Last War 一体化服务入口（单进程编排全部子服务，手写 {@code main()}，无 Spring Boot 启动壳）。
 *
 * <p>启动链路：读 {@code ServerConfig.xml} → 解析部署形态 → {@link AllInOneRuntimeBootstrap}
 * 按依赖图拓扑序编排 5 个子服装配入口与状态流转 → 注册 shutdown hook 逆序关闭。
 * CLUSTER 形态由 {@code DeploymentModeFactory} 构造 MySQL / Redis 实现。
 */
public class AllInOneApplication {

    private static final Logger LOGGER = LoggerFactory.getLogger(AllInOneApplication.class);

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
        LOGGER.info("============================================================");
        LOGGER.info("Starting Last War All-in-One Server Application");
        LOGGER.info("============================================================");
        try {
            createDataDirectory();
            DeploymentMode mode = startupComponent.deploymentModeFactory().resolveMode(args);
            ServerConfig config = startupComponent.serverConfigXml().load();
            LOGGER.info("All-in-One config loaded, keys={}, mode={}", config.getValues().size(), mode);
            AllInOneRuntimeBootstrap bootstrap = AllInOneRuntimeComponent.create().allInOneRuntimeBootstrap();
            bootstrap.start(config, mode);
            Runtime.getRuntime().addShutdownHook(
                Thread.ofVirtual().name("all-in-one-shutdown").unstarted(new AllInOneShutdownTask(bootstrap)));
            LOGGER.info("All-in-One Server Application started successfully (mode={})", mode);
        } catch (Exception e) {
            LOGGER.error("Failed to start All-in-One Server Application", e);
            System.exit(1);
        }
    }

    /** 创建数据目录与日志目录。 */
    private static void createDataDirectory() {
        File dataDir = new File("./data");
        if (!dataDir.exists() && !dataDir.mkdirs()) {
            LOGGER.error("Failed to create data directory: {}", dataDir.getAbsolutePath());
        }
        File logsDir = new File("./logs");
        if (!logsDir.exists() && !logsDir.mkdirs()) {
            LOGGER.error("Failed to create logs directory: {}", logsDir.getAbsolutePath());
        }
    }
}
