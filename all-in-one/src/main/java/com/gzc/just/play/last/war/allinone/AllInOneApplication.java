package com.gzc.just.play.last.war.allinone;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Last War All-in-One Server Application
 * 简化版本，只包含基本功能
 */
@SpringBootApplication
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