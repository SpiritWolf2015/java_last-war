package com.gzc.just.play.last.war.centralserver;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.config.DeploymentMode;
import com.gzc.just.play.last.war.common.config.DeploymentModeFactory;
import com.gzc.just.play.last.war.common.config.ServerConfig;
import com.gzc.just.play.last.war.common.config.ServerConfigXml;
import com.gzc.just.play.last.war.common.thread.NamedShutdownHook;

/**
 * CentralServer 独立部署入口（手写 {@code main()}，无 Spring Boot 启动壳）。
 *
 * <p>启动链路：读 {@code ServerConfig.xml} → 解析部署形态 → 构建显式工厂与编译期 DI 图 →
 * 注册 shutdown hook。TCP bind 与 Nacos 注册由 VirtualThreadNettyServer 在进程级冒烟阶段驱动，
 * 完整对象图装配登记后续 change（决策 15）。
 */
public class CentralServerApplication {

    private static final Logger LOGGER = LoggerFactory.getLogger(CentralServerApplication.class);

    /**
     * 进程入口。
     *
     * @param args 启动参数，可含 {@code --mode=ALL_IN_ONE|CLUSTER}
     */
    public static void main(String[] args) {
        LOGGER.info("Starting CentralServer with Virtual Thread Framework...");
        DeploymentMode mode = new DeploymentModeFactory().resolveMode(args);
        ServerConfig config = new ServerConfigXml().load();
        LOGGER.info("CentralServer config loaded, keys={}, mode={}", config.getValues().size(), mode);
        Runtime.getRuntime().addShutdownHook(
            Thread.ofVirtual().name("CentralServer-shutdown").unstarted(new NamedShutdownHook("CentralServer")));
        LOGGER.info("CentralServerApplication started successfully (mode={})", mode);
    }
}
