package com.gzc.just.play.last.war.sceneserver;

import com.gzc.just.play.last.war.sceneserver.handler.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

@SpringBootApplication
@Import({
        CreateBattleHandler.class,
        JoinBattleHandler.class,
        LeaveBattleHandler.class,
        StartBattleHandler.class,
        BattleActionHandler.class,
        BattleListHandler.class,
        PlayerStatusHandler.class,
        SceneNettyServerRefactored.class
})
public class SceneServerApplication {
    private static final Logger log = LoggerFactory.getLogger(SceneServerApplication.class);

    public static void main(String[] args) {
        log.info("Starting SceneServer Application with Virtual Thread Framework...");
        SpringApplication.run(SceneServerApplication.class, args);
        log.info("SceneServer Application started successfully with Virtual Thread Framework");
    }
}
