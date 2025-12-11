package com.gzc.just.play.last.war.centralserver;



import org.slf4j.Logger;

import org.slf4j.LoggerFactory;

import org.springframework.boot.SpringApplication;

import org.springframework.boot.autoconfigure.SpringBootApplication;

import org.springframework.context.annotation.Import;

import com.gzc.just.play.last.war.centralserver.handler.*;



/**

 * Central Server搴旂敤鍚鍔ㄧ被锛堥噸鏋勭増锛

 * 浣跨敤铏氭嫙绾跨▼澶勭悊妗嗘灦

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

    private static final Logger log = LoggerFactory.getLogger(CentralServerApplication.class);



    public static void main(String[] args) {

        log.info("Starting CentralServer Application with Virtual Thread Framework...");

        SpringApplication.run(CentralServerApplication.class, args);

        log.info("CentralServer Application started successfully with Virtual Thread Framework");

    }

}