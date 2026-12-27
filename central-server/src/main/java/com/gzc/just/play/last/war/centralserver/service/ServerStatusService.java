package com.gzc.just.play.last.war.centralserver.service;

import java.util.HashMap;
import java.util.Map;
import javax.inject.Inject;
import javax.inject.Singleton;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;

/**
 * 服务器状态服务
 * 监控并上报服务器状态与统计信息
 */
@Singleton
public class ServerStatusService implements ProcessService {

    /** 由图构造的默认实例。 */
    @Inject
    public ServerStatusService() {
    }
    private static final Logger LOGGER = LoggerFactory.getLogger(ServerStatusService.class);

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
        LOGGER.info("Server status service initialized");
    }

    /**
     * 更新连接指标
     */
    public void updateConnectionMetrics(int total, int active) {
        this.totalConnections = total;
        this.activeConnections = active;

        LOGGER.debug("Connection metrics updated: total={}, active={}", total, active);
    }

    /**
     * 记录服务器指标
     */
    public void recordMetric(String metric, Object value) {
        serverMetrics.put(metric, value);
        LOGGER.debug("Metric recorded: {}={}", metric, value);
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
