package com.gzc.just.play.last.war.test;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Test Client Application
 * 测试客户端应用
 */
@SpringBootApplication
public class TestClientApplication {
    private static final Logger log = LoggerFactory.getLogger(TestClientApplication.class);
    
    public static void main(String[] args) {
        log.info("Starting Test Client Application...");
        SpringApplication.run(TestClientApplication.class, args);
        log.info("Test Client Application started successfully");
    }
}