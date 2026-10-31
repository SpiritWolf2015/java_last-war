package com.gzc.just.play.last.war.allinone.listener;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * All-in-One启动完成监听器
 * 在所有Spring Bean初始化完成后，确保核心服务器已经启动
 */
@Component
public class AllInOneStartupListener {
    private static final Logger LOGGER = LoggerFactory.getLogger(AllInOneStartupListener.class);

    /**
     * 监听应用启动完成事件
     */
    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady(ApplicationReadyEvent event) {
        LOGGER.info("============================================================");
        LOGGER.info("All-in-One Server Application is ready");
        LOGGER.info("All core servers should now be running:");
        LOGGER.info("  - LoginServer on port 30001");
        LOGGER.info("  - GateServer on port 40001");
        LOGGER.info("  - SceneServer on port 50001");
        LOGGER.info("  - CentralServer on port 6001");
        LOGGER.info("  - BalanceServer on port 7001");
        LOGGER.info("  - HTTP Server on port 8088");
        LOGGER.info("============================================================");

        // 尝试验证关键服务器的可用性
        verifyServersStartup(event);
    }

    /**
     * 验证关键服务器是否已启动
     */
    private void verifyServersStartup(ApplicationReadyEvent event) {
        try {
            // 尝试获取SceneNettyServer Bean（通过反射避免直接导入）
            Object sceneServer = event.getApplicationContext().getBean("sceneNettyServer");
            if (sceneServer != null) {
                LOGGER.info("SceneServer bean initialized successfully");
            }

            // 尝试获取GateNettyServer Bean（通过反射避免直接导入）
            Object gateServer = event.getApplicationContext().getBean("gateNettyServer");
            if (gateServer != null) {
                LOGGER.info("GateServer bean initialized successfully");
            }

            // 尝试获取BalanceNettyServer Bean（通过反射避免直接导入）
            Object balanceServer = event.getApplicationContext().getBean("balanceNettyServer");
            if (balanceServer != null) {
                LOGGER.info("BalanceServer bean initialized successfully");
            }
        } catch (Exception e) {
            LOGGER.warn("Could not verify all servers during startup check: {}", e.getMessage());
        }
    }
}
