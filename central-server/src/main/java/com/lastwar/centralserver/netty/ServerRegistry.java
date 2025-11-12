package com.lastwar.centralserver.netty;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 服务器注册表
 * 管理所有注册的服务器
 */
@Component
@Slf4j
public class ServerRegistry {
    
    private final Map<String, ServerInfo> servers = new ConcurrentHashMap<>();
    
    /**
     * 注册服务器
     */
    public void registerServer(String serverType, String serverId, String host, Integer port) {
        String key = serverType + ":" + serverId;
        ServerInfo serverInfo = new ServerInfo(serverType, serverId, host, port, "ONLINE");
        
        servers.put(key, serverInfo);
        log.info("Server registered: {} - {}:{}", key, serverInfo);
    }
    
    /**
     * 更新服务器状态
     */
    public void updateServerStatus(String serverType, String serverId, String status) {
        String key = serverType + ":" + serverId;
        ServerInfo serverInfo = servers.get(key);
        
        if (serverInfo != null) {
            serverInfo.setStatus(status);
            log.info("Server status updated: {} - {}", key, status);
        }
    }
    
    /**
     * 转发用户数据到目标服务器
     */
    public void forwardUserData(String userId, String serverType, String data) {
        // 简化实现：直接记录日志
        // 实际实现应该找到对应的服务器连接并发送数据
        for (Map.Entry<String, ServerInfo> entry : servers.entrySet()) {
            if (entry.getKey().startsWith(serverType + ":")) {
                log.info("Forwarding data to server: {} for user: {}", entry.getKey(), userId);
                // 实际实现中，这里应该通过网络发送数据
            }
        }
    }
    
    /**
     * 获取所有服务器信息
     */
    public Map<String, ServerInfo> getAllServers() {
        return new HashMap<>(servers);
    }
    
    /**
     * 根据类型获取服务器
     */
    public Map<String, ServerInfo> getServersByType(String serverType) {
        Map<String, ServerInfo> result = new HashMap<>();
        
        for (Map.Entry<String, ServerInfo> entry : servers.entrySet()) {
            if (entry.getKey().startsWith(serverType + ":")) {
                result.put(entry.getKey(), entry.getValue());
            }
        }
        
        return result;
    }
    
    /**
     * 服务器信息
     */
    public static class ServerInfo {
        private final String serverType;
        private final String serverId;
        private final String host;
        private final Integer port;
        private String status;
        private long lastHeartbeat;
        
        public ServerInfo(String serverType, String serverId, String host, Integer port, String status) {
            this.serverType = serverType;
            this.serverId = serverId;
            this.host = host;
            this.port = port;
            this.status = status;
            this.lastHeartbeat = System.currentTimeMillis();
        }
        
        public String getServerType() {
            return serverType;
        }
        
        public String getServerId() {
            return serverId;
        }
        
        public String getHost() {
            return host;
        }
        
        public Integer getPort() {
            return port;
        }
        
        public String getStatus() {
            return status;
        }
        
        public void setStatus(String status) {
            this.status = status;
            this.lastHeartbeat = System.currentTimeMillis();
        }
        
        public long getLastHeartbeat() {
            return lastHeartbeat;
        }
        
        public void setLastHeartbeat(long lastHeartbeat) {
            this.lastHeartbeat = lastHeartbeat;
        }
        
        @Override
        public String toString() {
            return "ServerInfo{" +
                    "serverType='" + serverType + '\'' +
                    ", serverId='" + serverId + '\'' +
                    ", host='" + host + '\'' +
                    ", port=" + port +
                    ", status='" + status + '\'' +
                    '}';
        }
    }
}