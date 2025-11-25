package com.gzc.just.play.last.war.robot.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Simple Robot Client Application
 * 简单的机器人客户端应用程序
 */
public class SimpleRobotClientApplication {
    private static final Logger logger = LoggerFactory.getLogger(SimpleRobotClientApplication.class);

    public static void main(String[] args) {
        try {
            logger.info("Starting Simple Robot Client...");
            
            if (args.length > 0) {
                if ("robot-client".equals(args[0])) {
                    RobotClientApplication.main(args);
                } else if ("protocol-client".equals(args[0])) {
                    RobotProtocolClient.main(args);
                } else {
                    logger.error("Unknown client type: {}", args[0]);
                    printUsage();
                }
            } else {
                printUsage();
            }
        } catch (Exception e) {
            logger.error("Error running robot client", e);
        }
    }
    
    private static void printUsage() {
        System.out.println("Usage: java -jar robot-client.jar [client-type]");
        System.out.println("Client types:");
        System.out.println("  robot-client    - Run the Robot Client Application");
        System.out.println("  protocol-client - Run the Robot Protocol Client");
    }
}