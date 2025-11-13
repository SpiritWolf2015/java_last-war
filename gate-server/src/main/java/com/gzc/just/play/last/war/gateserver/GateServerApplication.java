package com.gzc.just.play.last.war.gateserver;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Gate Server Application
 * 网关服务器主类
 */
@SpringBootApplication
public class GateServerApplication {
    private static final Logger log = LoggerFactory.getLogger(GateServerApplication.class);
    
    public static void main(String[] args) {
        log.info("Starting Gate Server Application...");
        SpringApplication.run(GateServerApplication.class, args);
        log.info("Gate Server Application started successfully");
    }
}
