package com.gzc.just.play.last.war.allinone.robot;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 简化的机器人客户端管理器
 * 临时解决方案，避免包依赖问题
 */
@Component
public class SimpleRobotClientManager {
    private static final Logger log = LoggerFactory.getLogger(SimpleRobotClientManager.class);
    
    @Autowired
    private SimpleRobotClientProperties robotProperties;
    
    @Autowired
    private DiscoveryClient discoveryClient;
    
    // 管理器状态
    private volatile boolean running = false;
    private long startTime = 0;
    
    // 直接管理的机器人客户端列表
    private Map<Long, Object> robotClients = new ConcurrentHashMap<>();
    
    /**
     * 初始化机器人客户端
     */
    @PostConstruct
    public void initialize() {
        if (!robotProperties.isEnabled()) {
            log.info("Robot client is disabled, skipping initialization");
            return;
        }
        
        log.info("Initializing robot client manager...");
        
        // 设置管理器状态
        running = true;
        startTime = System.currentTimeMillis();
        
        log.info("Robot client manager initialized successfully");
    }
    
    /**
     * 更新服务器地址信息
     */
    private void updateServerAddresses() {
        try {
            // 获取登录服务器地址
            List<ServiceInstance> loginInstances = discoveryClient.getInstances("login-server");
            if (!loginInstances.isEmpty()) {
                ServiceInstance loginInstance = loginInstances.get(0);
                robotProperties.getLoginServer().setHost(loginInstance.getHost());
                robotProperties.getLoginServer().setPort(loginInstance.getPort());
                log.info("Login server address updated: {}:{}", 
                        loginInstance.getHost() + ":" + loginInstance.getPort());
            }
            
            // 获取网关服务器地址
            List<ServiceInstance> gateInstances = discoveryClient.getInstances("gate-server");
            if (!gateInstances.isEmpty()) {
                ServiceInstance gateInstance = gateInstances.get(0);
                robotProperties.getGateServer().setHost(gateInstance.getHost());
                robotProperties.getGateServer().setPort(gateInstance.getPort());
                log.info("Gate server address updated: {}:{}", 
                        gateInstance.getHost() + ":" + gateInstance.getPort());
            }
        } catch (Exception e) {
            log.error("Error updating server addresses", e);
        }
    }
    
    /**
     * 创建初始机器人
     */
    private void createInitialRobots() {
        int initialCount = robotProperties.getInitialCount();
        if (initialCount <= 0) {
            log.info("No initial robots configured");
            return;
        }
        
        log.info("Creating {} initial robots...", initialCount);
        
        for (int i = 0; i < initialCount; i++) {
            long robotId = robotProperties.getInitialRobotId() + (long)i;
            Map<String, Object> robotConfig = new HashMap<>();
            robotConfig.put("robotId", robotId);
            robotConfig.put("username", robotProperties.getRobotDefault().getUsernamePrefix() + "_" + robotId);
            robotConfig.put("password", robotProperties.getRobotDefault().getPassword());
            robotConfig.put("nickname", robotProperties.getRobotDefault().getNicknamePrefix() + "_" + robotId);
            robotConfig.put("sex", robotProperties.getRobotDefault().getSex());
            robotConfig.put("headerId", robotProperties.getRobotDefault().getHeaderId());
            robotConfig.put("platformId", robotProperties.getRobotDefault().getPlatformId());
            robotConfig.put("loginServerHost", robotProperties.getLoginServer().getHost());
            robotConfig.put("loginServerPort", robotProperties.getLoginServer().getPort());
            
            robotClients.put(robotId, robotConfig);
            log.info("Created robot: {}", robotId);
        }
        
        log.info("{} initial robots created successfully", initialCount);
    }
    
    /**
     * 清理资源
     */
    @PreDestroy
    public void cleanup() {
        running = false;
        
        // 停止所有机器人客户端
        RobotClientManagerUtils.cleanup();
        
        robotClients.clear();
        log.info("All robot clients stopped");
    }
    
    /**
     * 获取机器人统计信息
     */
    public Map<String, Object> getRobotStatistics() {
        int connectedCount = 0;
        int inBattleCount = 0;
        
        // 简化版不跟踪具体连接状态
        connectedCount = robotClients.size();
        
        Map<String, Object> stats = new HashMap<>();
        stats.put("robotCount", robotClients.size());
        stats.put("connectedCount", connectedCount);
        stats.put("inBattleCount", inBattleCount);
        stats.put("uptime", System.currentTimeMillis() - (this.startTime > 0 ? this.startTime : System.currentTimeMillis()));
        stats.put("running", running);
        stats.put("loginStateStats", new HashMap<>());
        stats.put("battleStateStats", new HashMap<>());
        
        return stats;
    }
    
    // 机器人管理器工具类
    private static class RobotClientManagerUtils {
        public static void cleanup() {
            // 简化版，不做实际清理
        }
    }
}