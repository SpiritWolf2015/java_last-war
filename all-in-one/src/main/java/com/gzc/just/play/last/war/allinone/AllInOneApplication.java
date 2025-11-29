package com.gzc.just.play.last.war.allinone;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisRepositoriesAutoConfiguration;
import org.springframework.context.annotation.ComponentScan;

/**
 * Last War All-in-One Server Application
 * 整合所有服务器模块到单一应用程序中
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
    "com.gzc.just.play.last.war.common"           // common模块
})
public class AllInOneApplication {
    private static final Logger log = LoggerFactory.getLogger(AllInOneApplication.class);

    public static void main(String[] args) {
        log.info("============================================================");
        log.info("Starting Last War All-in-One Server Application");
        log.info("Application will bind to 127.0.0.1:8088 (HTTP)");
        log.info("============================================================");
        
        try {
            // 启动Spring Boot应用
            SpringApplication.run(AllInOneApplication.class, args);
            
            log.info("All-in-One Server Application started successfully!");
            
        } catch (Exception e) {
            log.error("Failed to start All-in-One Server Application", e);
            System.exit(1);
        }
    }
}