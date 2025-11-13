package com.gzc.just.play.last.war.sceneserver;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * SceneServerApplication
 * SceneServer Application
 */
@SpringBootApplication
public class SceneServerApplication {
    private static final Logger log = LoggerFactory.getLogger(SceneServerApplication.class);
    
    public static void main(String[] args) {
        log.info("Starting SceneServer Application...");
        SpringApplication.run(SceneServerApplication.class, args);
        log.info("SceneServer Application started successfully");
    }
}
