package com.gzc.just.play.last.war.balanceserver;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

import com.gzc.just.play.last.war.balanceserver.config.BalanceServerConfiguration;

/**
 * Balance Server 应用启动类。
 *
 * <p>启动壳只保留 Spring Boot 的配置加载与 Nacos 集成；业务对象由
 * {@link BalanceServerConfiguration} 的显式清单构造，其中进程级单例由编译期 DI 图持有。
 */
@SpringBootApplication(scanBasePackages = "com.gzc.just.play.last.war")
@Import(BalanceServerConfiguration.class)
public class BalanceServerApplication {

    private static final Logger LOGGER = LoggerFactory.getLogger(BalanceServerApplication.class);

    public static void main(String[] args) {
        LOGGER.info("Starting BalanceServer Application with Virtual Thread Framework...");
        SpringApplication.run(BalanceServerApplication.class, args);
        LOGGER.info("BalanceServer Application started successfully with Virtual Thread Framework");
    }
}
