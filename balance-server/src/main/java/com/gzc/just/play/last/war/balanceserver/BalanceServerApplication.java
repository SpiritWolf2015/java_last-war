package com.gzc.just.play.last.war.balanceserver;



import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

import com.gzc.just.play.last.war.balanceserver.handler.HealthCheckHandler;
import com.gzc.just.play.last.war.balanceserver.handler.LoadBalanceHandler;
import com.gzc.just.play.last.war.balanceserver.handler.ServerListHandler;
import com.gzc.just.play.last.war.balanceserver.handler.ServerStatusHandler;



/**

 * Balance Server应用启动类（重构版）

 * 使用虚拟线程处理框架

 */

@SpringBootApplication(scanBasePackages = "com.gzc.just.play.last.war")

@Import({

    ServerStatusHandler.class,

    LoadBalanceHandler.class,

    ServerListHandler.class,

    HealthCheckHandler.class,

    BalanceNettyServer.class

})

public class BalanceServerApplication {

    private static final Logger LOGGER = LoggerFactory.getLogger(BalanceServerApplication.class);



    public static void main(String[] args) {

        LOGGER.info("Starting BalanceServer Application with Virtual Thread Framework...");

        SpringApplication.run(BalanceServerApplication.class, args);

        LOGGER.info("BalanceServer Application started successfully with Virtual Thread Framework");

    }

}
