package com.lastwar.loginserver.netty;

import com.lastwar.loginserver.message.GS2LSAskRegister;
import io.netty.channel.Channel;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * GateServer连接管理器
 */
@Component
@Slf4j
public class GateServerManager {
    
    // 存储所有GateServer连接
    private final Map<Integer, GateServerConnection> gateServers = new ConcurrentHashMap<>();
    
    // 连接ID生成器
    private final AtomicLong connectionIdGenerator = new AtomicLong(0);
    
    @Value("${gate.server.password:test_password}")
    private String gateServerPassword;
    
    /**
     * 注册GateServer
     */
    public void registerGateServer(Channel channel, GS2LSAskRegister registerRequest) {
        GateServerConnection connection = new GateServerConnection();
        connection.setConnectionId(connectionIdGenerator.incrementAndGet());
        connection.setChannel(channel);
        connection.setGateServerId(registerRequest.getGateServerId());
        connection.setGateServerIp(registerRequest.getGateServerIp());
        connection.setGateServerPort(registerRequest.getGateServerPort());
        connection.setMaxConnections(registerRequest.getMaxConnections());
        connection.setCurrentConnections(registerRequest.getCurrentConnections());
        connection.setRegisterTime(Instant.now());
        connection.setLastHeartbeatTime(Instant.now());
        connection.setActive(true);
        
        gateServers.put(registerRequest.getGateServerId(), connection);
        
        // 添加连接关闭监听器
        channel.closeFuture().addListener(future -> {
            log.warn("GateServer connection closed: {}:{}, connectionId: {}", 
                    registerRequest.getGateServerIp(), registerRequest.getGateServerPort(), connection.getConnectionId());
            connection.setActive(false);
        });
        
        log.info("GateServer registered: {}:{}, connectionId: {}, maxConnections: {}, currentConnections: {}", 
                registerRequest.getGateServerIp(), registerRequest.getGateServerPort(), 
                connection.getConnectionId(), registerRequest.getMaxConnections(), registerRequest.getCurrentConnections());
    }
    
    /**
     * 获取GateServer连接
     */
    public GateServerConnection getGateServer(int gateServerId) {
        GateServerConnection connection = gateServers.get(gateServerId);
        if (connection != null && connection.isActive()) {
            return connection;
        }
        return null;
    }
    
    /**
     * 获取所有活跃的GateServer
     */
    public Map<Integer, GateServerConnection> getAllActiveGateServers() {
        Map<Integer, GateServerConnection> activeServers = new ConcurrentHashMap<>();
        gateServers.forEach((id, connection) -> {
            if (connection.isActive()) {
                activeServers.put(id, connection);
            }
        });
        return activeServers;
    }
    
    /**
     * 获取负载最低的GateServer
     */
    public GateServerConnection getLowestLoadGateServer() {
        GateServerConnection lowestLoadServer = null;
        double lowestLoad = Double.MAX_VALUE;
        
        for (GateServerConnection connection : gateServers.values()) {
            if (!connection.isActive()) {
                continue;
            }
            
            if (connection.getMaxConnections() <= 0) {
                continue;
            }
            
            double load = (double) connection.getCurrentConnections() / connection.getMaxConnections();
            if (load < lowestLoad) {
                lowestLoad = load;
                lowestLoadServer = connection;
            }
        }
        
        return lowestLoadServer;
    }
    
    /**
     * 更新GateServer的当前连接数
     */
    public void updateGateServerConnections(int gateServerId, int currentConnections) {
        GateServerConnection connection = gateServers.get(gateServerId);
        if (connection != null) {
            connection.setCurrentConnections(currentConnections);
        }
    }
    
    /**
     * 更新GateServer的心跳时间
     */
    public void updateHeartbeat(int gateServerId) {
        GateServerConnection connection = gateServers.get(gateServerId);
        if (connection != null) {
            connection.setLastHeartbeatTime(Instant.now());
        }
    }
    
    /**
     * 注销GateServer
     */
    public void unregisterGateServer(int gateServerId) {
        GateServerConnection connection = gateServers.remove(gateServerId);
        if (connection != null) {
            connection.setActive(false);
            if (connection.getChannel() != null && connection.getChannel().isActive()) {
                connection.getChannel().close();
            }
            log.info("GateServer unregistered: {}, connectionId: {}", gateServerId, connection.getConnectionId());
        }
    }
    
    /**
     * 定时检查GateServer连接状态
     */
    @Scheduled(fixedDelay = 30000) // 每30秒执行一次
    public void checkGateServerHealth() {
        Instant now = Instant.now();
        
        for (Map.Entry<Integer, GateServerConnection> entry : gateServers.entrySet()) {
            int gateServerId = entry.getKey();
            GateServerConnection connection = entry.getValue();
            
            // 检查连接是否超时（60秒没有心跳）
            if (now.isAfter(connection.getLastHeartbeatTime().plusSeconds(60))) {
                log.warn("GateServer connection timeout: {}, connectionId: {}", gateServerId, connection.getConnectionId());
                unregisterGateServer(gateServerId);
            }
            // 检查连接是否已断开
            else if (connection.getChannel() == null || !connection.getChannel().isActive()) {
                log.warn("GateServer connection lost: {}, connectionId: {}", gateServerId, connection.getConnectionId());
                connection.setActive(false);
            }
        }
    }
    
    /**
     * 获取GateServer统计信息
     */
    public GateServerStats getGateServerStats() {
        GateServerStats stats = new GateServerStats();
        stats.setTotalGateServers(gateServers.size());
        
        int activeCount = 0;
        int totalCurrentConnections = 0;
        int totalMaxConnections = 0;
        
        for (GateServerConnection connection : gateServers.values()) {
            if (connection.isActive()) {
                activeCount++;
                totalCurrentConnections += connection.getCurrentConnections();
                totalMaxConnections += connection.getMaxConnections();
            }
        }
        
        stats.setActiveGateServers(activeCount);
        stats.setTotalCurrentConnections(totalCurrentConnections);
        stats.setTotalMaxConnections(totalMaxConnections);
        stats.setAverageLoad(totalMaxConnections > 0 ? (double) totalCurrentConnections / totalMaxConnections : 0);
        
        return stats;
    }
    
    /**
     * GateServer连接信息
     */
    @Data
    public static class GateServerConnection {
        private long connectionId;
        private Channel channel;
        private int gateServerId;
        private String gateServerIp;
        private int gateServerPort;
        private int maxConnections;
        private int currentConnections;
        private Instant registerTime;
        private Instant lastHeartbeatTime;
        private boolean active;
    }
    
    /**
     * GateServer统计信息
     */
    @Data
    public static class GateServerStats {
        private int totalGateServers;
        private int activeGateServers;
        private int totalCurrentConnections;
        private int totalMaxConnections;
        private double averageLoad;
    }
}