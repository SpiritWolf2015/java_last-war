package com.gzc.just.play.last.war.robot.client;

import com.gzc.just.play.last.war.robot.client.RobotProtocolClient;
import com.gzc.just.play.last.war.robot.client.VirtualThreadRobotClient;
import com.gzc.just.play.last.war.robot.handler.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

/**
 * Robot Client应用启动类（重构版）
 * 使用虚拟线程处理框架
 */
@SpringBootApplication(exclude = {
    org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration.class,
    org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration.class
})
@Import({
    RobotAskRetHandler.class,
    RobotLoginHandler.class,
    RobotPingRetHandler.class,
    RobotReconnectHandler.class,
    VirtualThreadRobotClient.class
})
public class RobotClientApplication {
    private static final Logger log = LoggerFactory.getLogger(RobotClientApplication.class);

    public static void main(String[] args) {
        try {
            log.info("Starting Robot Client Application with Virtual Thread Framework...");
            
            // If no arguments provided, run the robot protocol client
            if (args.length == 0) {
                log.info("Running RobotProtocolClient...");
                RobotProtocolClient.main(args);
            } else if (args.length > 0 && "--virtual".equals(args[0])) {
                // Run with virtual thread framework
                log.info("Running VirtualThreadRobotClient...");
                // Strip the --virtual argument before passing to Spring
                String[] springArgs = new String[args.length - 1];
                System.arraycopy(args, 1, springArgs, 0, springArgs.length);
                SpringApplication.run(RobotClientApplication.class, springArgs);
                log.info("Robot Client Application with Virtual Thread Framework started successfully");
            } else {
                // Otherwise, run the Spring Boot application
                SpringApplication.run(RobotClientApplication.class, args);
                log.info("Robot Client Application started successfully");
            }
        } catch (Exception e) {
            log.error("Error starting Robot Client Application", e);
        }
    }
}