package com.gzc.just.play.last.war.common.service;

import com.gzc.just.play.last.war.common.distributed.ServiceInstance;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 服务器注册服务
 * 管理服务器注册信息与状态
 */
@Service
public class ServerRegistryService {
    
    private static final Logger log = LoggerFactory.getLogger(ServerRegistryService.class);
    
    // 服务器注册信息
    private final ConcurrentHashMap<String, ServerInfo> serverRegistry = new ConcurrentHashMap<>();
    
    // 服务器负载信息
    private final ConcurrentHashMap<String, LoadInfo> serverLoadInfo = new ConcurrentHashMap<>();
    
    /**
     * 注册服务器
     * @param serverInfo 服务器信息
     * @return 是否注册成功
     */
    public boolean registerServer(ServerInfo serverInfo) {
        String serverId = serverInfo.getServerId();
        
        // 检查是否已注册
        if (serverRegistry.containsKey(serverId)) {
            log.warn("Server {} is already registered", serverId);
            return false;
        }
        
        // 注册服务器
        serverRegistry.put(serverId, serverInfo);
        serverLoadInfo.put(serverId, new LoadInfo());
        
        log.info("Registered server: {} at {}:{}", 
                 serverId, serverInfo.getHost(), serverInfo.getPort());
        return true;
    }
    
    /**
     * 注销服务器
     * @param serverId 服务器ID
     * @return 是否注销成功
     */
    public boolean unregisterServer(String serverId) {
        if (serverRegistry.remove(serverId) != null) {
            serverLoadInfo.remove(serverId);
            
            log.info("Unregistered server: {}", serverId);
            return true;
        }
        
        log.warn("Server {} is not registered", serverId);
        return false;
    }
    
    /**
     * 获取服务器信息
     * @param serverId 服务器ID
     * @return 服务器信息
     */
    public ServerInfo getServerInfo(String serverId) {
        return serverRegistry.get(serverId);
    }
    
    /**
     * 获取全部服务器信息
     * @return 全部服务器信息
     */
    public Map<String, ServerInfo> getAllServerInfo() {
        return Map.copyOf(serverRegistry);
    }
    
    /**
     * 获取指定服务的全部服务器实例
     * @param serviceName 服务名
     * @return 全部服务器实例
     */
    public List<ServiceInstance> getInstances(String serviceName) {
        return serverRegistry.values().stream()
                .filter(info -> serviceName.equals(info.getServiceName()))
                .map(info -> {
                    ServiceInstance instance = new ServiceInstance();
                    instance.setInstanceId(info.getServerId());
                    instance.setServiceName(info.getServiceName());
                    instance.setHost(info.getHost());
                    instance.setPort(info.getPort());
                    return instance;
                })
                .toList();
    }
    
    /**
     * 获取服务器状态
     * @param serverId 服务器ID
     * @return 服务器状态
     */
    public boolean isServerActive(String serverId) {
        return serverRegistry.containsKey(serverId);
    }
    
    /**
     * 更新服务器负载信息
     * @param serverId 服务器ID
     * @param loadInfo 负载信息
     */
    public void updateServerLoad(String serverId, LoadInfo loadInfo) {
        serverLoadInfo.put(serverId, loadInfo);
    }
    
    /**
     * 获取服务器负载信息
     * @param serverId 服务器ID
     * @return 负载信息
     */
    public LoadInfo getServerLoad(String serverId) {
        return serverLoadInfo.get(serverId);
    }
    
    /**
     * 获取全部服务器负载信息
     * @return 全部服务器负载信息
     */
    public Map<String, LoadInfo> getAllServerLoad() {
        return Map.copyOf(serverLoadInfo);
    }
    
    /**
     * 服务器信息类
     */
    public static class ServerInfo {
        private String serverId;
        private String serviceName;
        private String host;
        private int port;
        
        public ServerInfo() {
        }
        
        public ServerInfo(String serverId, String serviceName, String host, int port) {
            this.serverId = serverId;
            this.serviceName = serviceName;
            this.host = host;
            this.port = port;
        }
        
        public String getServerId() {
            return serverId;
        }
        
        public void setServerId(String serverId) {
            this.serverId = serverId;
        }
        
        public String getServiceName() {
            return serviceName;
        }
        
        public void setServiceName(String serviceName) {
            this.serviceName = serviceName;
        }
        
        public String getHost() {
            return host;
        }
        
        public void setHost(String host) {
            this.host = host;
        }
        
        public int getPort() {
            return port;
        }
        
        public void setPort(int port) {
            this.port = port;
        }
    }
    
    /**
     * 负载信息类
     */
    public static class LoadInfo {
        private long lastUpdateTime;
        private double cpuUsage;
        private double memoryUsage;
        private int activeConnections;
        private int requestCount;
        
        public LoadInfo() {
            this.lastUpdateTime = System.currentTimeMillis();
            this.cpuUsage = 0.0;
            this.memoryUsage = 0.0;
            this.activeConnections = 0;
            this.requestCount = 0;
        }
        
        public long getLastUpdateTime() {
            return lastUpdateTime;
        }
        
        public void setLastUpdateTime(long lastUpdateTime) {
            this.lastUpdateTime = lastUpdateTime;
        }
        
        public double getCpuUsage() {
            return cpuUsage;
        }
        
        public void setCpuUsage(double cpuUsage) {
            this.cpuUsage = cpuUsage;
        }
        
        public double getMemoryUsage() {
            return memoryUsage;
        }
        
        public void setMemoryUsage(double memoryUsage) {
            this.memoryUsage = memoryUsage;
        }
        
        public int getActiveConnections() {
            return activeConnections;
        }
        
        public void setActiveConnections(int activeConnections) {
            this.activeConnections = activeConnections;
        }
        
        public int getRequestCount() {
            return requestCount;
        }
        
        public void setRequestCount(int requestCount) {
            this.requestCount = requestCount;
        }
    }
}