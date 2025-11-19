package com.gzc.just.play.last.war.test;

import com.gzc.just.play.last.war.test.client.ProtocolTestClient;
import com.gzc.just.play.last.war.test.client.VirtualThreadTestClient;
import com.gzc.just.play.last.war.test.handler.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

/**
 * Test Client应用启动类（重构版）
 * 使用虚拟线程处理框架
 */
@SpringBootApplication
@Import({
    TestAskRetHandler.class,
    TestLoginHandler.class,
    TestPingRetHandler.class,
    TestReconnectHandler.class,
    VirtualThreadTestClient.class
})
public class TestClientApplication {
    private static final Logger log = LoggerFactory.getLogger(TestClientApplication.class);

    public static void main(String[] args) {
        try {
            log.info("Starting Test Client Application with Virtual Thread Framework...");
            
            // If no arguments provided, run the protocol test client
            if (args.length == 0) {
                log.info("Running ProtocolTestClient...");
                ProtocolTestClient.main(args);
            } else if (args.length > 0 && "--virtual".equals(args[0])) {
                // Run with virtual thread framework
                log.info("Running VirtualThreadTestClient...");
                // Strip the --virtual argument before passing to Spring
                String[] springArgs = new String[args.length - 1];
                System.arraycopy(args, 1, springArgs, 0, springArgs.length);
                SpringApplication.run(TestClientApplication.class, springArgs);
                log.info("Test Client Application with Virtual Thread Framework started successfully");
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
