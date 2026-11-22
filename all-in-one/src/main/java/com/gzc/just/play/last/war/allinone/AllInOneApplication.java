package com.gzc.just.play.last.war.allinone;

import java.io.File;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.config.DeploymentMode;
import com.gzc.just.play.last.war.common.config.DeploymentModeFactory;
import com.gzc.just.play.last.war.common.config.ServerConfig;
import com.gzc.just.play.last.war.common.config.ServerConfigXml;
import com.gzc.just.play.last.war.common.thread.NamedShutdownHook;

/**
 * Last War 一体化服务入口（单进程拉起全部子服务，手写 {@code main()}，无 Spring Boot 启动壳）。
 *
 * <p>启动链路：读 {@code ServerConfig.xml} → 解析部署形态 → 构建显式工厂与编译期 DI 图 →
 * 注册 shutdown hook。各子服务的 TCP bind 与 Nacos 注册由 VirtualThreadNettyServer 驱动，
 * 完整对象图装配登记后续 change（决策 15）。
 */
public class AllInOneApplication {

    private static final Logger LOGGER = LoggerFactory.getLogger(AllInOneApplication.class);

    /**
     * 进程入口。
     *
     * @param args 启动参数，可含 {@code --mode=ALL_IN_ONE|CLUSTER}
     */
    public static void main(String[] args) {
        LOGGER.info("============================================================");
        LOGGER.info("Starting Last War All-in-One Server Application");
        LOGGER.info("============================================================");
        try {
            createDataDirectory();
            DeploymentMode mode = new DeploymentModeFactory().resolveMode(args);
            ServerConfig config = new ServerConfigXml().load();
            LOGGER.info("All-in-One config loaded, keys={}, mode={}", config.getValues().size(), mode);
            Runtime.getRuntime().addShutdownHook(
                Thread.ofVirtual().name("all-in-one-shutdown").unstarted(new NamedShutdownHook("All-In-One")));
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
