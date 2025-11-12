package com.lastwar.balanceserver.netty;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 负载均衡器
 * 根据不同算法分配服务器给客户端
 */
@Component
@Slf4j
public class LoadBalancer {
    
    @Value("${balance.algorithm:round-robin}")
    private String algorithm;
    
    private final Map<String, ServerGroup> serverGroups = new ConcurrentHashMap<>();
    private final Map<String, AtomicInteger> roundRobinCounters = new ConcurrentHashMap<>();
    
    /**
     * 添加服务器组
     */
    public void addServerGroup(String groupType, ServerGroup serverGroup) {
        serverGroups.put(groupType, serverGroup);
        roundRobinCounters.put(groupType, new AtomicInteger(0));
        log.info("Added server group: {} with {} servers", groupType, serverGroup.getServers().size());
    }
    
    /**
     * 获取下一个服务器
     */
    public ServerInfo getNextServer(String groupType) {
        ServerGroup group = serverGroups.get(groupType);
        if (group == null || group.getServers().isEmpty()) {
            log.warn("No available servers for group: {}", groupType);
            return null;
        }
        
        switch (algorithm) {
            case "round-robin":
                return getNextServerRoundRobin(groupType, group);
            case "least-connections":
                return getNextServerLeastConnections(groupType, group);
            case "random":
                return getNextServerRandom(groupType, group);
            default:
                return getNextServerRoundRobin(groupType, group);
        }
    }
    
    /**
     * 轮询算法
     */
    private ServerInfo getNextServerRoundRobin(String groupType, ServerGroup group) {
        List<ServerInfo> servers = group.getAvailableServers();
        if (servers.isEmpty()) {
            return null;
        }
        
        AtomicInteger counter = roundRobinCounters.get(groupType);
        int index = counter.getAndIncrement() % servers.size();
        ServerInfo selectedServer = servers.get(index);
        
        log.debug("Selected server by round-robin: {} for group: {}", selectedServer, groupType);
        return selectedServer;
    }
    
    /**
     * 最少连接算法
     */
    private ServerInfo getNextServerLeastConnections(String groupType, ServerGroup group) {
        List<ServerInfo> servers = group.getAvailableServers();
        if (servers.isEmpty()) {
            return null;
        }
        
        ServerInfo selectedServer = servers.get(0);
        int minConnections = selectedServer.getConnections();
        
        for (ServerInfo server : servers) {
            if (server.getConnections() < minConnections) {
                minConnections = server.getConnections();
                selectedServer = server;
            }
        }
        
        log.debug("Selected server by least-connections: {} for group: {}", selectedServer, groupType);
        return selectedServer;
    }
    
    /**
     * 随机算法
     */
    private ServerInfo getNextServerRandom(String groupType, ServerGroup group) {
        List<ServerInfo> servers = group.getAvailableServers();
        if (servers.isEmpty()) {
            return null;
        }
        
        int index = (int) (Math.random() * servers.size());
        ServerInfo selectedServer = servers.get(index);
        
        log.debug("Selected server by random: {} for group: {}", selectedServer, groupType);
        return selectedServer;
    }
    
    /**
     * 获取所有服务器组
     */
    public Map<String, ServerGroup> getAllServerGroups() {
        return new ConcurrentHashMap<>(serverGroups);
    }
    
    /**
     * 更新服务器状态
     */
    public void updateServerStatus(String serverId, boolean isOnline) {
        for (Map.Entry<String, ServerGroup> entry : serverGroups.entrySet()) {
            ServerInfo server = entry.getValue().getServer(serverId);
            if (server != null) {
                server.setOnline(isOnline);
                log.info("Updated server status: {} = {}", serverId, isOnline);
            }
        }
    }
    
    /**
     * 获取服务器信息
     */
    public ServerInfo getServerInfo(String serverId) {
        for (Map.Entry<String, ServerGroup> entry : serverGroups.entrySet()) {
            ServerInfo server = entry.getValue().getServer(serverId);
            if (server != null) {
                return server;
            }
        }
        return null;
    }
    
    /**
     * 服务器组
     */
    public static class ServerGroup {
        private final String groupType;
        private final List<ServerInfo> servers;
        
        public ServerGroup(String groupType, List<ServerInfo> servers) {
            this.groupType = groupType;
            this.servers = new ArrayList<>(servers);
        }
        
        public String getGroupType() {
            return groupType;
        }
        
        public List<ServerInfo> getServers() {
            return new ArrayList<>(servers);
        }
        
        public List<ServerInfo> getAvailableServers() {
            List<ServerInfo> availableServers = new ArrayList<>();
            for (ServerInfo server : servers) {
                if (server.isOnline()) {
                    availableServers.add(server);
                }
            }
            return availableServers;
        }
        
        public ServerInfo getServer(String serverId) {
            for (ServerInfo server : servers) {
                if (server.getServerId().equals(serverId)) {
                    return server;
                }
            }
            return null;
        }
    }
    
    /**
     * 服务器信息
     */
    public static class ServerInfo {
        private final String serverId;
        private final String host;
        private final int port;
        private final int maxConnections;
        private final int weight;
        private boolean isOnline;
        private int connections;
        private long lastHeartbeat;
        
        public ServerInfo(String serverId, String host, int port, int maxConnections, int weight) {
            this.serverId = serverId;
            this.host = host;
            this.port = port;
            this.maxConnections = maxConnections;
            this.weight = weight;
            this.isOnline = true;
            this.connections = 0;
            this.lastHeartbeat = System.currentTimeMillis();
        }
        
        public String getServerId() {
            return serverId;
        }
        
        public String getHost() {
            return host;
        }
        
        public int getPort() {
            return port;
        }
        
        public int getMaxConnections() {
            return maxConnections;
        }
        
        public int getWeight() {
            return weight;
        }
        
        public boolean isOnline() {
            return isOnline;
        }
        
        public void setOnline(boolean isOnline) {
            this.isOnline = isOnline;
            if (isOnline) {
                this.lastHeartbeat = System.currentTimeMillis();
            }
        }
        
        public int getConnections() {
            return connections;
        }
        
        public void incrementConnections() {
            this.connections++;
        }
        
        public void decrementConnections() {
            if (this.connections > 0) {
                this.connections--;
            }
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
                    "serverId='" + serverId + '\'' +
                    ", host='" + host + '\'' +
                    ", port=" + port +
                    ", maxConnections=" + maxConnections +
                    ", weight=" + weight +
                    ", isOnline=" + isOnline +
                    ", connections=" + connections +
                    '}';
        }
    }
}