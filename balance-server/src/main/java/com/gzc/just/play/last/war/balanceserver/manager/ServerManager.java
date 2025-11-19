package com.gzc.just.play.last.war.balanceserver.manager;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 服务器管理器
 * 管理所有注册的服务器，提供负载均衡和健康检查功能
 */
@Component
public class ServerManager {
    private static final Logger logger = LoggerFactory.getLogger(ServerManager.class);

    // 服务器ID到服务器信息的映射
    private final ConcurrentHashMap<Long, ServerInfo> servers = new ConcurrentHashMap<>();

    // 平衡服务器启动时间
    private final long startTime = System.currentTimeMillis();

    // 服务器ID生成器
    private final AtomicLong serverIdGenerator = new AtomicLong(10000);

    @PostConstruct
    public void init() {
        // 初始化一些默认的服务器（示例）
        addDefaultServers();

        logger.info("ServerManager initialized with {} servers", servers.size());
    }

    /**
     * 添加默认服务器（示例）
     */
    private void addDefaultServers() {
        // 添加一些示例场景服务器
        addServer(new ServerInfo(
                serverIdGenerator.incrementAndGet(),
                "SceneServer-1",
                "scene",
                "127.0.0.1",
                8081,
                0,
                100,
                "running",
                System.currentTimeMillis()
        ));

        addServer(new ServerInfo(
                serverIdGenerator.incrementAndGet(),
                "SceneServer-2",
                "scene",
                "127.0.0.1",
                8082,
                20,
                100,
                "running",
                System.currentTimeMillis()
        ));

        // 添加一些示例登录服务器
        addServer(new ServerInfo(
                serverIdGenerator.incrementAndGet(),
                "LoginServer-1",
                "login",
                "127.0.0.1",
                8083,
                5,
                50,
                "running",
                System.currentTimeMillis()
        ));

        // 添加一些示例中心服务器
        addServer(new ServerInfo(
                serverIdGenerator.incrementAndGet(),
                "CentralServer-1",
                "central",
                "127.0.0.1",
                8084,
                30,
                100,
                "running",
                System.currentTimeMillis()
        ));
    }

    /**
     * 服务器信息类
     */
    public static class ServerInfo {
        private final long serverId;
        private final String serverName;
        private final String serverType;
        private final String host;
        private final int port;
        private volatile int currentLoad;
        private final int maxLoad;
        private volatile String status;
        private final long registerTime;
        private volatile long lastHeartbeatTime;

        public ServerInfo(long serverId, String serverName, String serverType, String host, int port,
                          int currentLoad, int maxLoad, String status, long registerTime) {
            this.serverId = serverId;
            this.serverName = serverName;
            this.serverType = serverType;
            this.host = host;
            this.port = port;
            this.currentLoad = currentLoad;
            this.maxLoad = maxLoad;
            this.status = status;
            this.registerTime = registerTime;
            this.lastHeartbeatTime = registerTime;
        }

        // Getters
        public long getServerId() {
            return serverId;
        }

        public String getServerName() {
            return serverName;
        }

        public String getServerType() {
            return serverType;
        }

        public String getHost() {
            return host;
        }

        public int getPort() {
            return port;
        }

        public int getCurrentLoad() {
            return currentLoad;
        }

        public int getMaxLoad() {
            return maxLoad;
        }

        public String getStatus() {
            return status;
        }

        public long getRegisterTime() {
            return registerTime;
        }

        public long getLastHeartbeatTime() {
            return lastHeartbeatTime;
        }

        // Setters
        public void setCurrentLoad(int currentLoad) {
            this.currentLoad = currentLoad;
        }

        public void setStatus(String status) {
            this.status = status;
        }

        public void setLastHeartbeatTime(long lastHeartbeatTime) {
            this.lastHeartbeatTime = lastHeartbeatTime;
        }

        /**
         * 获取负载百分比
         */
        public double getLoadPercentage() {
            return maxLoad > 0 ? (double) currentLoad / maxLoad * 100 : 0;
        }
    }

    /**
     * 添加服务器
     */
    public boolean addServer(ServerInfo serverInfo) {
        if (servers.containsKey(serverInfo.getServerId())) {
            logger.warn("Server {} already exists, updating", serverInfo.getServerId());
        }

        servers.put(serverInfo.getServerId(), serverInfo);
        logger.info("Added server: {} ({})", serverInfo.getServerName(), serverInfo.getServerId());
        return true;
    }

    /**
     * 移除服务器
     */
    public boolean removeServer(long serverId) {
        ServerInfo serverInfo = servers.remove(serverId);
        if (serverInfo != null) {
            logger.info("Removed server: {} ({})", serverInfo.getServerName(), serverId);
            return true;
        }
        return false;
    }

    /**
     * 更新服务器状态
     */
    public boolean updateServerStatus(long serverId, Map<String, Object> statusUpdate) {
        ServerInfo serverInfo = servers.get(serverId);
        if (serverInfo == null) {
            logger.warn("Server {} not found for status update", serverId);
            return false;
        }

        // 更新负载
        if (statusUpdate.containsKey("load")) {
            try {
                int load = Integer.parseInt(statusUpdate.get("load").toString());
                serverInfo.setCurrentLoad(load);
            } catch (Exception e) {
                logger.error("Invalid load value for server {}: {}", serverId, statusUpdate.get("load"));
            }
        }

        // 更新状态
        if (statusUpdate.containsKey("status")) {
            serverInfo.setStatus(statusUpdate.get("status").toString());
        }

        // 更新心跳时间
        serverInfo.setLastHeartbeatTime(System.currentTimeMillis());

        logger.debug("Updated status for server: {}", serverId);
        return true;
    }

    /**
     * 获取服务器信息
     */
    public ServerInfo getServerInfo(long serverId) {
        return servers.get(serverId);
    }

    /**
     * 获取服务器状态（Map格式）
     */
    public Map<String, Object> getServerStatus(long serverId) {
        ServerInfo serverInfo = servers.get(serverId);
        if (serverInfo == null) {
            return null;
        }

        Map<String, Object> map = new HashMap<>();
        map.put("serverId", serverInfo.getServerId());
        map.put("serverName", serverInfo.getServerName());
        map.put("serverType", serverInfo.getServerType());
        map.put("host", serverInfo.getHost());
        map.put("port", serverInfo.getPort());
        map.put("load", serverInfo.getCurrentLoad());
        map.put("maxLoad", serverInfo.getMaxLoad());
        map.put("loadPercentage", serverInfo.getLoadPercentage());
        map.put("status", serverInfo.getStatus());
        map.put("registerTime", serverInfo.getRegisterTime());
        map.put("lastHeartbeatTime", serverInfo.getLastHeartbeatTime());
        return map;
    }

    /**
     * 获取服务器健康状态
     */
    public Map<String, Object> getServerHealthStatus(long serverId) {
        ServerInfo serverInfo = servers.get(serverId);
        if (serverInfo == null) {
            return null;
        }

        long timeSinceLastHeartbeat = System.currentTimeMillis() - serverInfo.getLastHeartbeatTime();
        boolean isHealthy = "running".equals(serverInfo.getStatus()) &&
                timeSinceLastHeartbeat < 30000; // 30秒内有心跳认为健康

        return Map.of(
                "serverId", serverInfo.getServerId(),
                "serverType", serverInfo.getServerType(),
                "status", serverInfo.getStatus(),
                "healthy", isHealthy,
                "loadPercentage", serverInfo.getLoadPercentage(),
                "timeSinceLastHeartbeat", timeSinceLastHeartbeat
        );
    }

    /**
     * 获取所有服务器状态
     */
    public List<Map<String, Object>> getAllServerStatus() {
        List<Map<String, Object>> serverStatusList = new ArrayList<>();

        for (ServerInfo serverInfo : servers.values()) {
            serverStatusList.add(getServerStatus(serverInfo.getServerId()));
        }

        return serverStatusList;
    }

    /**
     * 获取所有服务器信息
     */
    public List<ServerInfo> getAllServers() {
        return new ArrayList<>(servers.values());
    }

    /**
     * 根据类型获取服务器列表
     */
    public List<Map<String, Object>> getServersByType(String serverType) {
        List<Map<String, Object>> serverList = new ArrayList<>();

        for (ServerInfo serverInfo : servers.values()) {
            if (serverType.equals(serverInfo.getServerType())) {
                serverList.add(getServerStatus(serverInfo.getServerId()));
            }
        }

        return serverList;
    }

    /**
     * 获取负载最小的服务器
     */
    public Map<String, Object> getLeastLoadedServer() {
        ServerInfo leastLoadedServer = null;
        int minLoad = Integer.MAX_VALUE;

        for (ServerInfo serverInfo : servers.values()) {
            if ("running".equals(serverInfo.getStatus()) &&
                    serverInfo.getCurrentLoad() < minLoad &&
                    serverInfo.getCurrentLoad() < serverInfo.getMaxLoad()) {

                minLoad = serverInfo.getCurrentLoad();
                leastLoadedServer = serverInfo;
            }
        }

        return leastLoadedServer != null ? getServerStatus(leastLoadedServer.getServerId()) : null;
    }

    /**
     * 根据类型获取负载最小的服务器
     */
    public Map<String, Object> getLeastLoadedServerByType(String serverType) {
        ServerInfo leastLoadedServer = null;
        int minLoad = Integer.MAX_VALUE;

        for (ServerInfo serverInfo : servers.values()) {
            if (serverType.equals(serverInfo.getServerType()) &&
                    "running".equals(serverInfo.getStatus()) &&
                    serverInfo.getCurrentLoad() < minLoad &&
                    serverInfo.getCurrentLoad() < serverInfo.getMaxLoad()) {

                minLoad = serverInfo.getCurrentLoad();
                leastLoadedServer = serverInfo;
            }
        }

        return leastLoadedServer != null ? getServerStatus(leastLoadedServer.getServerId()) : null;
    }

    /**
     * 获取活跃连接数（示例）
     */
    public int getActiveConnectionCount() {
        // 实际实现中应该统计实际的活跃连接数
        // 这里返回一个示例值
        return 42;
    }

    /**
     * 获取服务器总数
     */
    public int getTotalServerCount() {
        return servers.size();
    }

    /**
     * 获取启动时间
     */
    public long getStartTime() {
        return startTime;
    }
}