package com.gzc.just.play.last.war.centralserver.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * 服务器状态服务
 * 监控并上报服务器状态与统计信息
 */
@Service("central-serverStatusService")
public class ServerStatusService {
    private static final Logger logger = LoggerFactory.getLogger(ServerStatusService.class);
    
    // 服务器统计信息
    private long startTime;
    private int totalConnections;
    private int activeConnections;
    private final Map<String, Object> serverMetrics = new HashMap<>();
    
    /**
     * 初始化服务器状态跟踪
     */
    public void initialize() {
        startTime = System.currentTimeMillis();
        logger.info("Server status service initialized");
    }
    
    /**
     * 更新连接指标
     */
    public void updateConnectionMetrics(int total, int active) {
        this.totalConnections = total;
        this.activeConnections = active;
        
        logger.debug("Connection metrics updated: total={}, active={}", total, active);
    }
    
    /**
     * 记录服务器指标
     */
    public void recordMetric(String metric, Object value) {
        serverMetrics.put(metric, value);
        logger.debug("Metric recorded: {}={}", metric, value);
    }
    
    /**
     * 查询服务器运行时长（毫秒）
     */
    public long getUptime() {
        return System.currentTimeMillis() - startTime;
    }
    
    /**
     * 查询服务器统计信息
     */
    public Map<String, Object> getServerStats() {
        Map<String, Object> stats = new HashMap<>();
        stats.put("uptime", getUptime());
        stats.put("totalConnections", totalConnections);
        stats.put("activeConnections", activeConnections);
        stats.putAll(serverMetrics);
        
        return stats;
    }
    
    /**
     * 查询服务器状态
     */
    public Map<String, Object> getServerStatus() {
        Map<String, Object> status = new HashMap<>();
        status.put("serverId", "central-server-01");
        status.put("status", "online");
        status.put("uptime", getUptime());
        status.put("totalConnections", totalConnections);
        status.put("activeConnections", activeConnections);
        status.putAll(serverMetrics);
        
        return status;
    }
}