package com.gzc.just.play.last.war.allinone;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Last War All-in-One Server Application
 * 整合所有服务器模块到单个JAR包中运行
 * 
 * 启动说明：
 * 1. 默认启动所有服务器模块
 * 2. 可以通过--spring.profiles.active参数指定启动特定模块
 * 3. 各模块运行在独立的线程中，监听127.0.0.1的不同端口
 * 
 * 启动参数示例：
 * - 启动所有模块：java -jar all-in-one.jar
 * - 只启动登录和网关：java -jar all-in-one.jar --spring.profiles.active=login,gate
 * - 只启动场景服务器：java -jar all-in-one.jar --spring.profiles.active=scene
 */
@SpringBootApplication
@EnableAsync
@EnableScheduling
@EntityScan(basePackages = {
    "com.gzc.just.play.last.war.sceneserver",
    "com.gzc.just.play.last.war.loginserver",
    "com.gzc.just.play.last.war.centralserver",
    "com.gzc.just.play.last.war.balanceserver",
    "com.gzc.just.play.last.war.gateserver",
    "com.gzc.just.play.last.war.robot.client"
})
@ComponentScan(basePackages = {
    "com.gzc.just.play.last.war.sceneserver",
    "com.gzc.just.play.last.war.gateserver", 
    "com.gzc.just.play.last.war.loginserver",
    "com.gzc.just.play.last.war.centralserver",
    "com.gzc.just.play.last.war.balanceserver",
    "com.gzc.just.play.last.war.robot.client",
    "com.gzc.just.play.last.war.common",
    "com.gzc.just.play.last.war.allinone"
})
public class AllInOneApplication {
    private static final Logger log = LoggerFactory.getLogger(AllInOneApplication.class);
    
    private static final ExecutorService serverExecutor = Executors.newVirtualThreadPerTaskExecutor();

    public static void main(String[] args) {
        log.info("============================================================");
        log.info("🚀 Starting Last War All-in-One Server Application");
        log.info("📦 Integrated Server Modules: Scene, Gate, Login, Central, Balance, Robot");
        log.info("🌐 All servers will bind to 127.0.0.1 with different ports");
        log.info("============================================================");
        
        try {
            // 启动Spring Boot应用
            SpringApplication.run(AllInOneApplication.class, args);
            
            log.info("✅ All-in-One Server Application started successfully!");
            log.info("📊 Server Status:");
            log.info("   • Login Server:    127.0.0.1:30001 (Netty) / 8080 (HTTP)");
            log.info("   • Gate Server:     127.0.0.1:40001 (Netty) / 8082 (HTTP)");
            log.info("   • Scene Server:    127.0.0.1:50001 (Netty) / 8083 (HTTP)");
            log.info("   • Central Server:  127.0.0.1:60001 (Netty) / 8084 (HTTP)");
            log.info("   • Balance Server:  127.0.0.1:70001 (Netty) / 8085 (HTTP)");
            log.info("   • Robot Client:    127.0.0.1:8083 (HTTP)");
            
        } catch (Exception e) {
            log.error("❌ Failed to start All-in-One Server Application", e);
            System.exit(1);
        }
    }
    
    /**
     * 虚拟线程执行器，用于并行启动各个服务器模块
     */
    @Bean
    @Profile("!test")
    public ExecutorService virtualThreadExecutor() {
        return serverExecutor;
    }
    
    /**
     * 优雅关闭钩子
     */
    static {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            log.info("🛑 Shutting down All-in-One Server Application...");
            serverExecutor.shutdown();
            log.info("✅ All-in-One Server Application shutdown completed");
        }));
    }
}