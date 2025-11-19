package com.gzc.just.play.last.war.centralserver;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;
import com.gzc.just.play.last.war.centralserver.handler.*;
import com.gzc.just.play.last.war.centralserver.CentralNettyServer;

/**
 * Central Server应用启动类（重构版）
 * 使用虚拟线程处理框架
 */
@SpringBootApplication
@Import({
    ServerStatusHandler.class,
    UserMessageHandler.class,
    MatchmakingHandler.class,
    RankingHandler.class,
    CentralNettyServer.class
})
public class CentralServerApplicationRefactored {
    private static final Logger log = LoggerFactory.getLogger(CentralServerApplicationRefactored.class);

    public static void main(String[] args) {
        log.info("Starting CentralServer Application with Virtual Thread Framework...");
        SpringApplication.run(CentralServerApplicationRefactored.class, args);
        log.info("CentralServer Application started successfully with Virtual Thread Framework");
    }
}