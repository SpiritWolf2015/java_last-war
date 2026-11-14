package com.gzc.just.play.last.war.centralserver;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

import com.gzc.just.play.last.war.centralserver.config.CentralBattleConfiguration;
import com.gzc.just.play.last.war.centralserver.config.CentralHandlerConfiguration;
import com.gzc.just.play.last.war.centralserver.config.CentralMiscConfiguration;
import com.gzc.just.play.last.war.centralserver.config.CentralNettyConfiguration;
import com.gzc.just.play.last.war.centralserver.config.CentralServiceConfiguration;

/**
 * Central Server 应用启动类。
 *
 * <p>启动壳只保留 Spring Boot 的配置加载与 Nacos 集成；业务对象由
 * {@code Central*Configuration} 系列显式清单配置类构造（handler / service / battle /
 * 散类 / NettyServer 共 5 个）。
 */
@SpringBootApplication(scanBasePackages = "com.gzc.just.play.last.war")
@Import({CentralHandlerConfiguration.class, CentralServiceConfiguration.class,
    CentralBattleConfiguration.class, CentralMiscConfiguration.class, CentralNettyConfiguration.class})
public class CentralServerApplication {

    private static final Logger LOGGER = LoggerFactory.getLogger(CentralServerApplication.class);

    public static void main(String[] args) {
        LOGGER.info("Starting CentralServer Application with Virtual Thread Framework...");
        SpringApplication.run(CentralServerApplication.class, args);
        LOGGER.info("CentralServer Application started successfully with Virtual Thread Framework");
    }
}
