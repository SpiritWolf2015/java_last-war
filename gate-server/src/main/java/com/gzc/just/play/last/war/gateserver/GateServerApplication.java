package com.gzc.just.play.last.war.gateserver;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

import com.gzc.just.play.last.war.gateserver.config.GateServerConfiguration;

/**
 * Gate Server 应用启动类。
 *
 * <p>启动壳只保留 Spring Boot 的配置加载与 Nacos 集成；业务对象由
 * {@link GateServerConfiguration} 的显式清单构造。
 */
@SpringBootApplication(scanBasePackages = "com.gzc.just.play.last.war")
@Import(GateServerConfiguration.class)
public class GateServerApplication {

    private static final Logger LOGGER = LoggerFactory.getLogger(GateServerApplication.class);

    public static void main(String[] args) {
        LOGGER.info("Starting Gate Server Application with Virtual Thread Framework...");
        SpringApplication.run(GateServerApplication.class, args);
        LOGGER.info("Gate Server Application started successfully with Virtual Thread Framework");
    }
}
