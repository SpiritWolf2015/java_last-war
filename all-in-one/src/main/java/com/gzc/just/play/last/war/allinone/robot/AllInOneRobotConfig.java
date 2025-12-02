package com.gzc.just.play.last.war.allinone.robot;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import com.gzc.just.play.last.war.allinone.robot.SimpleRobotClientManager;
import com.gzc.just.play.last.war.allinone.robot.SimpleRobotManagerConfig;

/**
 * All-in-One模式机器人客户端配置和集成
 * 通过配置开关控制是否启动机器人客户端
 */
@Configuration
public class AllInOneRobotConfig implements ApplicationListener<ApplicationReadyEvent> {
    private static final Logger log = LoggerFactory.getLogger(AllInOneRobotConfig.class);
    
    @Autowired
    private Environment environment;
    
    private SimpleRobotClientManager robotManager;
    
    /**
     * 创建机器人管理器配置Bean
     */
    @Bean
    public SimpleRobotClientProperties robotClientProperties() {
        SimpleRobotClientProperties properties = new SimpleRobotClientProperties();
        
        // 从配置文件读取机器人参数
        properties.setMaxRobots(environment.getProperty("robot.client.max-robots", Integer.class, 50));
        properties.setInitialRobotId(environment.getProperty("robot.client.initial-robot-id", Integer.class, 10000));
        properties.setHeartbeatInterval(environment.getProperty("robot.client.heartbeat-interval", Long.class, 1000L));
        properties.setReconnectInterval(environment.getProperty("robot.client.reconnect-interval", Long.class, 5000L));
        
        // 服务器连接配置
        properties.getLoginServer().setHost(environment.getProperty("robot.client.login.server.host", "127.0.0.1"));
        properties.getLoginServer().setPort(environment.getProperty("robot.client.login.server.port", Integer.class, 30001));
        properties.getGateServer().setHost(environment.getProperty("robot.client.gate.server.host", "127.0.0.1"));
        properties.getGateServer().setPort(environment.getProperty("robot.client.gate.server.port", Integer.class, 40001));
        
        log.info("Robot client properties initialized: maxRobots={}, initialRobotId={}", 
                properties.getMaxRobots(), properties.getInitialRobotId());
        return properties;
    }
    
    /**
     * 创建机器人管理器Bean
     * 只有在启动机器人客户端配置为true时才创建
     */
    @Bean
    public SimpleRobotClientManager robotManager(SimpleRobotClientProperties properties) {
        boolean enabled = environment.getProperty("robot.client.enabled", Boolean.class, false);
        if (!enabled) {
            log.info("Robot client disabled, skipping RobotManager bean creation");
            return null;
        }
        
        log.info("Creating RobotManager with properties: maxRobots={}, initialRobotId={}", 
                properties.getMaxRobots(), properties.getInitialRobotId());
        
        robotManager = new SimpleRobotClientManager();
        return robotManager;
    }
    
    @Override
    public void onApplicationEvent(ApplicationReadyEvent event) {
        boolean enabled = environment.getProperty("robot.client.enabled", Boolean.class, false);
        if (!enabled) {
            log.info("Robot client is disabled, skipping initialization");
            return;
        }
        
        // 等待其他服务器完全启动
        int startupDelay = environment.getProperty("robot.client.startup-delay", Integer.class, 5000);
        log.info("Robot client is enabled, will start after {}ms delay", startupDelay);
        
        try {
            Thread.sleep(startupDelay);
            
            if (robotManager != null) {
                log.info("Starting RobotManager...");
                robotManager.initialize();
                
                log.info("Robot client integration completed successfully");
            } else {
                log.error("RobotManager bean not found, Robot client cannot start");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("Robot client startup interrupted", e);
        } catch (Exception e) {
            log.error("Failed to initialize robot client", e);
        }
    }
    
    /**
     * 创建初始机器人
     */
    private void createInitialRobots() {
        int initialRobotCount = environment.getProperty("robot.client.initial-count", Integer.class, 5);
        if (initialRobotCount <= 0) {
            return;
        }
        
        log.info("Creating {} initial robots...", initialRobotCount);
        // 使用简化的方式，直接调用robotManager的方法
        // robotManager.createInitialRobots(); // 这个方法已经在initialize()中调用
    }
}