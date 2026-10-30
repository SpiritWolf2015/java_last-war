package com.gzc.just.play.last.war.sceneserver;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;

@SpringBootApplication
@ComponentScan(
    basePackages = {
        "com.gzc.just.play.last.war.sceneserver",
        "com.gzc.just.play.last.war.common"
    },
    excludeFilters = {
        @ComponentScan.Filter(
            type = FilterType.REGEX,
            pattern = "com\\.gzc\\.just\\.play\\.last\\.war\\.common\\.share\\..*"
        ),
        @ComponentScan.Filter(
            type = FilterType.REGEX,
            pattern = "com\\.gzc\\.just\\.play\\.last\\.war\\.common\\.auth\\.RedisGateTokenService"
        )
    }
)
public class SceneServerApplication {
    private static final Logger LOGGER = LoggerFactory.getLogger(SceneServerApplication.class);

    public static void main(String[] args) {
        LOGGER.info("Starting SceneServer Application with Virtual Thread Framework...");
        SpringApplication.run(SceneServerApplication.class, args);
        LOGGER.info("SceneServer Application started successfully with Virtual Thread Framework");
    }
}
