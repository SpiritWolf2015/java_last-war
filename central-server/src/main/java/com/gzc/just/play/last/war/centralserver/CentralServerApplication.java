package com.gzc.just.play.last.war.centralserver;



import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

import com.gzc.just.play.last.war.centralserver.handler.MatchmakingHandler;
import com.gzc.just.play.last.war.centralserver.handler.RankingHandler;
import com.gzc.just.play.last.war.centralserver.handler.ServerStatusHandler;
import com.gzc.just.play.last.war.centralserver.handler.UserMessageHandler;



/**

 * Central Server应用启动类（重构版）

 * 使用虚拟线程处理框架

 */

@SpringBootApplication(scanBasePackages = "com.gzc.just.play.last.war")

@Import({

    ServerStatusHandler.class,

    UserMessageHandler.class,

    MatchmakingHandler.class,

    RankingHandler.class,

    CentralNettyServer.class

})

public class CentralServerApplication {

    private static final Logger LOGGER = LoggerFactory.getLogger(CentralServerApplication.class);



    public static void main(String[] args) {

        LOGGER.info("Starting CentralServer Application with Virtual Thread Framework...");

        SpringApplication.run(CentralServerApplication.class, args);

        LOGGER.info("CentralServer Application started successfully with Virtual Thread Framework");

    }

}
