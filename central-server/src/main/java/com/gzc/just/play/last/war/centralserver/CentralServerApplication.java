package com.gzc.just.play.last.war.centralserver;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * CentralServerApplication
 * CentralServer Application
 */
@SpringBootApplication
public class CentralServerApplication {
    private static final Logger log = LoggerFactory.getLogger(CentralServerApplication.class);
    
    public static void main(String[] args) {
        log.info("Starting CentralServer Application...");
        SpringApplication.run(CentralServerApplication.class, args);
        log.info("CentralServer Application started successfully");
    }
}
