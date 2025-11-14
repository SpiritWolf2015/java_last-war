package com.gzc.just.play.last.war.test;

import com.gzc.just.play.last.war.test.client.ProtocolTestClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class TestClientApplication {
    private static final Logger log = LoggerFactory.getLogger(TestClientApplication.class);

    public static void main(String[] args) {
        try {
            log.info("Starting Test Client Application...");
            
            // If no arguments provided, run the protocol test client
            if (args.length == 0) {
                log.info("Running ProtocolTestClient...");
                ProtocolTestClient.main(args);
            } else {
                // Otherwise, run the Spring Boot application
                SpringApplication.run(TestClientApplication.class, args);
                log.info("Test Client Application started successfully");
            }
        } catch (Exception e) {
            log.error("Error starting Test Client Application", e);
        }
    }
}
