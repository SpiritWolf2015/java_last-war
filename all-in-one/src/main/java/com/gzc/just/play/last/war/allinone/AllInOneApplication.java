package com.gzc.just.play.last.war.allinone;

import java.io.File;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisRepositoriesAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import com.gzc.just.play.last.war.balanceserver.BalanceNettyServer;
import com.gzc.just.play.last.war.centralserver.CentralNettyServer;
import com.gzc.just.play.last.war.gateserver.GateNettyServer;
import com.gzc.just.play.last.war.loginserver.LoginNettyServer;
import com.gzc.just.play.last.war.sceneserver.SceneNettyServer;

/**
 * Last War 一体化服务启动类（单进程拉起全部子服务）
 * 整合所有服务器模块到单一应用程序中
 *
 * 在此模式下，以下服务器将自动启动：
 * - LoginServer（端口 30001）：用户认证和登录【必需的核心服务】
 * - GateServer（端口 40001）：网关，连接转发【必需的核心服务】
 * - SceneServer（端口 50001）：场景和战斗管理【必需的核心服务】
 * - CentralServer（端口 6001）：中央服务器，状态同步【必需的核心服务】
 * - BalanceServer（端口 7001）：负载均衡【必需的核心服务】
 * - RobotClient：机器人客户端，用于压力测试【可选】
 *
 * HTTP服务在端口 8088 上运行
 */
@SpringBootApplication(exclude = {
    RedisAutoConfiguration.class,
    RedisRepositoriesAutoConfiguration.class
})
@ComponentScan(basePackages = {
    "com.gzc.just.play.last.war.allinone",        // all-in-one模块
    "com.gzc.just.play.last.war.sceneserver",     // scene-server模块
    "com.gzc.just.play.last.war.gateserver",      // gate-server模块
    "com.gzc.just.play.last.war.loginserver",     // login-server模块
    "com.gzc.just.play.last.war.centralserver",   // central-server模块
    "com.gzc.just.play.last.war.balanceserver",   // balance-server模块
    "com.gzc.just.play.last.war.common",          // common模块
    "com.gzc.just.play.last.war.robotclient",     // robot-client模块
})
@Import({
    com.gzc.just.play.last.war.loginserver.LoginNettyServer.class,
    com.gzc.just.play.last.war.gateserver.GateNettyServer.class,
    com.gzc.just.play.last.war.sceneserver.SceneNettyServer.class,
    com.gzc.just.play.last.war.centralserver.CentralNettyServer.class,
    com.gzc.just.play.last.war.balanceserver.BalanceNettyServer.class,
    AllInOneApplication.NettyServerBeans.class
})
public class AllInOneApplication {

    @Configuration
    static class NettyServerBeans {
        @Bean(name = "loginNettyServer")
        @ConditionalOnMissingBean(LoginNettyServer.class)
        public LoginNettyServer loginNettyServer() {
            return new LoginNettyServer();
        }

        @Bean(name = "gateNettyServer")
        @ConditionalOnMissingBean(GateNettyServer.class)
        public GateNettyServer gateNettyServer() {
            return new GateNettyServer();
        }

        @Bean(name = "sceneNettyServer")
        @ConditionalOnMissingBean(SceneNettyServer.class)
        public SceneNettyServer sceneNettyServer() {
            return new SceneNettyServer();
        }

        @Bean(name = "centralNettyServer")
        @ConditionalOnMissingBean(CentralNettyServer.class)
        public CentralNettyServer centralNettyServer() {
            return new CentralNettyServer();
        }

        @Bean(name = "balanceNettyServer")
        @ConditionalOnMissingBean(BalanceNettyServer.class)
        public BalanceNettyServer balanceNettyServer() {
            return new BalanceNettyServer();
        }
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(AllInOneApplication.class);

    public static void main(String[] args) {
        LOGGER.info("============================================================");
        LOGGER.info("Starting Last War All-in-One Server Application");
        LOGGER.info("All-in-One Mode: robot-client is not REQUIRED");
        LOGGER.info("Application will bind to 127.0.0.1:8088 (HTTP)");
        LOGGER.info("============================================================");

        try {
            // 设置默认profile
            System.setProperty("spring.profiles.active", "dev-all-in-one");
            // all-in-one 里关闭 Spring Cloud Nacos 的自动注册：
            // 统一改用 VirtualThreadNettyServer 在 TCP bind 成功后注册，并携带 tcpReady=true 元数据
            System.setProperty("spring.cloud.nacos.discovery.register-enabled", "false");
            // 避免 classpath 多模块 application.yml 互相覆盖导致 name 不确定
            System.setProperty("spring.application.name", "all-in-one-server");

            // 创建data目录（如果不存在）
            createDataDirectory();

            // 启动Spring Boot应用
            SpringApplication.run(AllInOneApplication.class, args);

            LOGGER.info("All-in-One Server Application started successfully!");
            LOGGER.info("All required server modules (SceneServer, BalanceServer) should now be running!");

        } catch (Exception e) {
            LOGGER.error("Failed to start All-in-One Server Application", e);
            System.exit(1);
        }
    }

    /**
     * 创建data目录（如果不存在）
     */
    private static void createDataDirectory() {
        try {
            File dataDir = new File("./data");
            if (!dataDir.exists()) {
                boolean created = dataDir.mkdirs();
                if (created) {
                    LOGGER.info("Data directory created successfully: {}", dataDir.getAbsolutePath());
                } else {
                    LOGGER.error("Failed to create data directory: {}", dataDir.getAbsolutePath());
                }
            } else {
                LOGGER.info("Data directory already exists: {}", dataDir.getAbsolutePath());
            }

            // 同时创建logs目录
            File logsDir = new File("./logs");
            if (!logsDir.exists()) {
                boolean created = logsDir.mkdirs();
                if (created) {
                    LOGGER.info("Logs directory created successfully: {}", logsDir.getAbsolutePath());
                } else {
                    LOGGER.error("Failed to create logs directory: {}", logsDir.getAbsolutePath());
                }
            } else {
                LOGGER.info("Logs directory already exists: {}", logsDir.getAbsolutePath());
            }
        } catch (Exception e) {
            LOGGER.error("Error creating directories", e);
        }
    }
}
