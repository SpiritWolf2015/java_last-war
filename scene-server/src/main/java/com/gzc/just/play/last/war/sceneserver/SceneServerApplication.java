package com.gzc.just.play.last.war.sceneserver;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.config.DeploymentMode;
import com.gzc.just.play.last.war.common.config.ServerConfig;
import com.gzc.just.play.last.war.common.config.ServerStartup;
import com.gzc.just.play.last.war.common.config.StartupComponent;
import com.gzc.just.play.last.war.sceneserver.bootstrap.SceneRuntimeBootstrap;
import com.gzc.just.play.last.war.sceneserver.bootstrap.SceneShutdownTask;
import com.gzc.just.play.last.war.sceneserver.config.SceneRuntimeComponent;

/**
 * SceneServer 独立部署入口（手写 {@code main()}，无 Spring Boot 启动壳）。
 *
 * <p>启动链路：读 {@code ServerConfig.xml} → 解析部署形态 → {@link SceneRuntimeBootstrap}
 * 完成完整对象图装配与网络监听 → 注册 shutdown hook 逆序关闭。
 */
public class SceneServerApplication {

    private static final Logger LOGGER = LoggerFactory.getLogger(SceneServerApplication.class);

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
        LOGGER.info("Starting SceneServer with Virtual Thread Framework...");
        try {
            DeploymentMode mode = startupComponent.deploymentModeFactory().resolveMode(args);
            ServerConfig config = startupComponent.serverConfigXml().load();
            LOGGER.info("SceneServer config loaded, keys={}, mode={}", config.getValues().size(), mode);
            SceneRuntimeBootstrap bootstrap = SceneRuntimeComponent.create().sceneRuntimeBootstrap();
            bootstrap.start(config, mode);
            Runtime.getRuntime().addShutdownHook(
                Thread.ofVirtual().name("SceneServer-shutdown").unstarted(new SceneShutdownTask(bootstrap)));
            LOGGER.info("SceneServerApplication started successfully (mode={})", mode);
        } catch (Exception e) {
            LOGGER.error("Failed to start SceneServer Application", e);
            System.exit(1);
        }
    }
}
