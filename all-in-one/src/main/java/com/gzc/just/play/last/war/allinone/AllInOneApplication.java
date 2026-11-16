package com.gzc.just.play.last.war.allinone;

import java.io.File;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.data.jdbc.JdbcRepositoriesAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisRepositoriesAutoConfiguration;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;

import com.gzc.just.play.last.war.sceneserver.SceneNettyServer;

/**
 * Last War 一体化服务启动类（单进程拉起全部子服务）
 * 整合所有服务器模块到单一应用程序中
 *
 * 在此模式下，以下服务器将自动启动：
 * - LoginServer（端口 31001）：用户认证和登录【必需的核心服务】
 * - GateServer（端口 40001）：网关，连接转发【必需的核心服务】
 * - SceneServer（端口 50001）：场景和战斗管理【必需的核心服务】
 * - CentralServer（端口 6001）：中央服务器，状态同步【必需的核心服务】
 * - BalanceServer（端口 7001）：负载均衡【必需的核心服务】
 * - RobotClient：机器人客户端，用于压力测试【可选】
 *
 * HTTP服务在端口 8088 上运行
 */
/**
 * 8.2c-8b-1d-2 收窄实证：显式排除 {@code JdbcRepositoriesAutoConfiguration}。
 *
 * <p>项目使用 Spring Data JPA（12 个仓储接口，由 {@code @EnableJpaRepositories} 扫描）+ 手写
 * {@code JdbcTemplate}（SQLite），{@code Found 0 JDBC repository interfaces}，不使用 Spring Data JDBC。
 * 收窄前该自动配置靠 {@code @ConditionalOnBean} 的时序侥幸未匹配；收窄后 bean 注册顺序变化，
 * {@code transactionManager} + {@code namedParameterJdbcTemplate} 齐备使其激活，随后为 SQLite
 * 解析不出 {@code Dialect}（{@code NoDialectException}）导致启动失败。显式排除是稳定的架构决策，
 * 与既有 {@code RedisRepositoriesAutoConfiguration} 排除同构，SHALL NOT 依赖扫描时序隐式抑制。
 */
@SpringBootApplication(exclude = {
    JdbcRepositoriesAutoConfiguration.class,
    RedisAutoConfiguration.class,
    RedisRepositoriesAutoConfiguration.class
})
/**
 * 8.2c-8b-1d-2 收窄：只扫描 all-in-one 启动壳配置包，SHALL NOT 扫描任何业务包。
 *
 * <p>各模块显式 bean 清单 / 图入口配置类由 {@link AllInOneApplication} 的 {@code @Import} 经
 * {@code AllInOneImportConfiguration} 集中导入（78 项）；Spring Data JPA 仓储接口由
 * {@code SQLiteDataSourceConfig} / {@code DatabaseConfig} 上的 {@code @EnableJpaRepositories} 独立扫描；
 * 2 个 {@code @Profile} 互斥的 {@code StatusRepository} 实现类亦已按类 {@code @Import}。
 * 门禁用例 {@code AllInOneImportCoverageTest} 断言本注解的 basePackages 恒为启动壳单包。
 */
@ComponentScan(basePackages = {
    "com.gzc.just.play.last.war.allinone"         // 启动壳配置包
})
@Import({
    SceneNettyServer.class,
    com.gzc.just.play.last.war.balanceserver.config.BalanceServerConfiguration.class,
    com.gzc.just.play.last.war.allinone.config.AllInOneConfiguration.class,
    com.gzc.just.play.last.war.allinone.config.AllInOneImportConfiguration.class
})
public class AllInOneApplication {

    /**
     * 1d-2 收窄实证：删除历史兜底内部类 {@code NettyServerBeans}（{@code @Bean} +
     * {@code @ConditionalOnMissingBean} 用在普通 {@code @Configuration} 上不规范）。
     * 收窄前靠 {@code @ComponentScan} 先注册 {@code SceneNettyServer} 抑制兜底；收窄后
     * 显式 {@code @Import(SceneNettyServer.class)} 与兜底处理时序反转，兜底被误激活导致
     * {@code BeanDefinitionOverrideException: sceneNettyServer}。{@code SceneNettyServer} 已显式导入，
     * 兜底 SHALL NOT 保留。
     */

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
