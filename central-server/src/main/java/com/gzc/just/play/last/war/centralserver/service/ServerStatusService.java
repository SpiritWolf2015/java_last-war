package com.gzc.just.play.last.war.centralserver.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 涓蹇冩湇鍔″櫒鐘舵佹湇鍔
 * 绠＄悊涓蹇冩湇鍔″櫒鐨勭姸鎬佷俊鎭
 */
@Service
public class ServerStatusService {
    private static final Logger logger = LoggerFactory.getLogger(ServerStatusService.class);
    
    // 鏈嶅姟鍣ㄥ惎鍔ㄦ椂闂
    private final long startTime = System.currentTimeMillis();
    
    // 澶勭悊鐨勬秷鎭鏁伴噺
    private final AtomicLong messageCount = new AtomicLong(0);
    
    // 鍦ㄧ嚎鐜╁舵暟閲
    private volatile int onlinePlayerCount = 0;
    
    // 褰撳墠绯荤粺璐熻浇
    private volatile double systemLoad = 0.0;
    
    @PostConstruct
    public void init() {
        logger.info("ServerStatusService initialized");
    }
    
    /**
     * 鑾峰彇鏈嶅姟鍣ㄧ姸鎬
     */
    public Map<String, Object> getServerStatus() {
        Map<String, Object> serverStatus = new HashMap<>();
        
        // 鍩烘湰淇℃伅
        serverStatus.put("serverType", "central");
        serverStatus.put("status", "running");
        serverStatus.put("startTime", startTime);
        serverStatus.put("uptime", System.currentTimeMillis() - startTime);
        
        // 缁熻′俊鎭
        serverStatus.put("messageCount", messageCount.get());
        serverStatus.put("onlinePlayerCount", onlinePlayerCount);
        serverStatus.put("systemLoad", systemLoad);
        
        // 绯荤粺淇℃伅
        serverStatus.put("availableProcessors", Runtime.getRuntime().availableProcessors());
        
        // 鍐呭瓨淇℃伅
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
     * 澧炲姞娑堟伅璁℃暟
     */
    public void incrementMessageCount() {
        messageCount.incrementAndGet();
    }
    
    /**
     * 璁剧疆鍦ㄧ嚎鐜╁舵暟閲
     */
    public void setOnlinePlayerCount(int count) {
        this.onlinePlayerCount = count;
    }
    
    /**
     * 鑾峰彇鍦ㄧ嚎鐜╁舵暟閲
     */
    public int getOnlinePlayerCount() {
        return onlinePlayerCount;
    }
    
    /**
     * 璁剧疆绯荤粺璐熻浇
     */
    public void setSystemLoad(double load) {
        this.systemLoad = load;
    }
    
    /**
     * 鑾峰彇绯荤粺璐熻浇
     */
    public double getSystemLoad() {
        return systemLoad;
    }
    
    /**
     * 鑾峰彇鏈嶅姟鍣ㄨ繍琛屾椂闂
     */
    public long getUptime() {
        return System.currentTimeMillis() - startTime;
    }
}