package com.gzc.just.play.last.war.centralserver.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 中心服务器状态服务
 * 管理中心服务器的状态信息
 */
@Service
public class ServerStatusService {
    private static final Logger logger = LoggerFactory.getLogger(ServerStatusService.class);
    
    // 服务器启动时间
    private final long startTime = System.currentTimeMillis();
    
    // 处理的消息数量
    private final AtomicLong messageCount = new AtomicLong(0);
    
    // 在线玩家数量
    private volatile int onlinePlayerCount = 0;
    
    // 当前系统负载
    private volatile double systemLoad = 0.0;
    
    @PostConstruct
    public void init() {
        logger.info("ServerStatusService initialized");
    }
    
    /**
     * 获取服务器状态
     */
    public Map<String, Object> getServerStatus() {
        Map<String, Object> serverStatus = new HashMap<>();
        
        // 基本信息
        serverStatus.put("serverType", "central");
        serverStatus.put("status", "running");
        serverStatus.put("startTime", startTime);
        serverStatus.put("uptime", System.currentTimeMillis() - startTime);
        
        // 统计信息
        serverStatus.put("messageCount", messageCount.get());
        serverStatus.put("onlinePlayerCount", onlinePlayerCount);
        serverStatus.put("systemLoad", systemLoad);
        
        // 系统信息
        serverStatus.put("availableProcessors", Runtime.getRuntime().availableProcessors());
        
        // 内存信息
        Runtime runtime = Runtime.getRuntime();
        long totalMemory = runtime.totalMemory();
        long freeMemory = runtime.freeMemory();
        long usedMemory = totalMemory - freeMemory;
        long maxMemory = runtime.maxMemory();
        
        Map<String, Long> memoryInfo = new HashMap<>();
        memoryInfo.put("total", totalMemory);
        memoryInfo.put("used", usedMemory);
        memoryInfo.put("free", freeMemory);
        memoryInfo.put("max", maxMemory);
        memoryInfo.put("usagePercentage", maxMemory > 0 ? (usedMemory * 100 / maxMemory) : 0);
        
        serverStatus.put("memory", memoryInfo);
        
        return serverStatus;
    }
    
    /**
     * 增加消息计数
     */
    public void incrementMessageCount() {
        messageCount.incrementAndGet();
    }
    
    /**
     * 设置在线玩家数量
     */
    public void setOnlinePlayerCount(int count) {
        this.onlinePlayerCount = count;
    }
    
    /**
     * 获取在线玩家数量
     */
    public int getOnlinePlayerCount() {
        return onlinePlayerCount;
    }
    
    /**
     * 设置系统负载
     */
    public void setSystemLoad(double load) {
        this.systemLoad = load;
    }
    
    /**
     * 获取系统负载
     */
    public double getSystemLoad() {
        return systemLoad;
    }
    
    /**
     * 获取服务器运行时间
     */
    public long getUptime() {
        return System.currentTimeMillis() - startTime;
    }
}