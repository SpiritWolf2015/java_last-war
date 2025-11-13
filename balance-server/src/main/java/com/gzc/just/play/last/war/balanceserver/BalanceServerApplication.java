package com.gzc.just.play.last.war.balanceserver;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * BalanceServerApplication
 * BalanceServer Application
 */
@SpringBootApplication
public class BalanceServerApplication {
    private static final Logger log = LoggerFactory.getLogger(BalanceServerApplication.class);
    
    public static void main(String[] args) {
        log.info("Starting BalanceServer Application...");
        SpringApplication.run(BalanceServerApplication.class, args);
        log.info("BalanceServer Application started successfully");
    }
}
