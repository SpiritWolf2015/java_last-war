package com.gzc.just.play.last.war.loginserver;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * LoginServerApplication
 * LoginServer Application
 */
@SpringBootApplication
public class LoginServerApplication {
    private static final Logger log = LoggerFactory.getLogger(LoginServerApplication.class);
    
    public static void main(String[] args) {
        log.info("Starting LoginServer Application...");
        SpringApplication.run(LoginServerApplication.class, args);
        log.info("LoginServer Application started successfully");
    }
}
