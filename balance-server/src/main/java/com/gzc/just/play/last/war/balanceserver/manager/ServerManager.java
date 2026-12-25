package com.gzc.just.play.last.war.balanceserver.manager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.balanceserver.global.GlobalActorCommandSink;
import com.gzc.just.play.last.war.common.distributed.ServiceInstance;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;

/**
 * 服务器管理器
 *
 * 旧实现是启动时写入一组 127.0.0.1 的默认服务器（静态配置残留）。
 * 现在改为：以 Nacos(ServiceDiscovery) 为唯一数据源，维护 tcpReady=true 的服务实例视图。
 */
public class ServerManager implements ProcessService, ServerIdSequence, ServerViewRefreshSink {

    private static final Logger LOGGER = LoggerFactory.getLogger(ServerManager.class);

    /**
     * 对外暴露的“服务器 ID -> 服务器信息”映射（供 handler 查询）
     */
    private final ConcurrentHashMap<Long, ServerInfo> servers = new ConcurrentHashMap<>();

    /**
     * 映射关系：instanceKey（service@host:port） -> serverId
     */
    private final ConcurrentHashMap<String, Long> instanceKeyToId = new ConcurrentHashMap<>();

    private long serverIdGenerator = 10000L;

    // BalanceServer 启动时间
    private final long startTime = System.currentTimeMillis();

    private final ServiceDiscovery serviceDiscovery;

    /**
     * Balance 侧通常需要感知的服务集合（用于 server list / load-balance 等调试接口）。
     * 注意：这里的名字是 Nacos 的 serviceName（对应各模块 spring.application.name）。
     */
    private final List<String> watchServices = List.of(
        "scene-server",
        "gate-server",
        "login-server",
        "central-server");

    /**
     * 构造服务器管理器。
     *
     * @param serviceDiscovery Nacos 服务发现客户端
     */
    public ServerManager(ServiceDiscovery serviceDiscovery) {
        this.serviceDiscovery = serviceDiscovery;
    }

    /**
     * 订阅 Nacos 服务视图，由图入口在装配完成后显式调用，不再由容器回调。
     */
    public void init(GlobalActorCommandSink commandSink) {
        for (String serviceName : watchServices) {
            try {
                // 初次拉取
                refreshService(serviceName, safeGetHealthy(serviceName));

                // 订阅变更
                serviceDiscovery.subscribe(serviceName, new ServiceRefreshListener(this, serviceName, commandSink));
                LOGGER.info("ServerManager subscribed service: {}", serviceName);
            } catch (Exception e) {
                LOGGER.error("ServerManager failed to subscribe service: {}", serviceName, e);
            }
        }

        LOGGER.info("ServerManager initialized. watchedServices={}, currentServers={}", watchServices.size(),
            servers.size());
    }

    /** 在全局 actor 线程内分配下一个服务器 ID。 */
    @Override
    public long nextId() {
        return ++serverIdGenerator;
    }

    /** 在全局 actor 线程内刷新指定服务的实例视图。 */
    @Override
    public void refreshServers(String serviceName, List<ServiceInstance> instances) {
        refreshService(serviceName, instances);
    }

    /** 取消 Nacos 订阅，由图入口在进程关闭时显式调用。 */
    public void shutdown() {
        for (String serviceName : watchServices) {
            try {
                serviceDiscovery.unsubscribe(serviceName);
            } catch (Exception e) {
                LOGGER.debug("Ignore unsubscribe failure for service={}: {}", serviceName, e.getMessage());
            }
        }
    }

    private List<ServiceInstance> safeGetHealthy(String serviceName) {
        try {
            return serviceDiscovery.getHealthyInstances(serviceName);
        } catch (Exception e) {
            LOGGER.debug("getHealthyInstances failed: service={}, err={}", serviceName, e.getMessage());
            return List.of();
        }
    }

    void refreshService(String serviceName, List<ServiceInstance> instances) {
        // 只保留 tcpReady=true 的实例
        List<ServiceInstance> ready = new ArrayList<>();
        for (ServiceInstance instance : instances) {
            if (isTcpReady(instance)) {
                ready.add(instance);
            }
        }

        // 新实例集合
        Set<String> newKeys = new HashSet<>();
        for (ServiceInstance ins : ready) {
            String key = instanceKey(serviceName, ins);
            newKeys.add(key);

            long serverId = instanceKeyToId.computeIfAbsent(key, new ServerIdAllocator(this));

            ServerInfo info = new ServerInfo(
                serverId,
                buildServerName(serviceName, ins),
                resolveServerType(serviceName, ins),
                ins.getHost(),
                ins.getPort(),
                0,
                resolveMaxLoad(ins),
                "running",
                System.currentTimeMillis());

            servers.put(serverId, info);
        }

        // 清理该 serviceName 下已消失的实例
        for (Map.Entry<String, Long> entry : instanceKeyToId.entrySet()) {
            String key = entry.getKey();
            if (!key.startsWith(serviceName + "@")) {
                continue;
            }
            if (newKeys.contains(key)) {
                continue;
            }
            Long serverId = entry.getValue();
            instanceKeyToId.remove(key);
            if (serverId != null) {
                servers.remove(serverId);
            }
        }

        LOGGER.debug("Refreshed service={}, readyCount={}, totalServers={}", serviceName, ready.size(), servers.size());
    }

    private String instanceKey(String serviceName, ServiceInstance ins) {
        return serviceName + "@" + ins.getHost() + ":" + ins.getPort();
    }

    private boolean isTcpReady(ServiceInstance instance) {
        String tcpReady = instance.getMetadata("tcpReady");
        return "true".equalsIgnoreCase(tcpReady);
    }

    private String buildServerName(String serviceName, ServiceInstance ins) {
        return serviceName + "@" + ins.getHost() + ":" + ins.getPort();
    }

    private int resolveMaxLoad(ServiceInstance ins) {
        try {
            String maxLoad = ins.getMetadata("maxLoad");
            if (maxLoad == null || maxLoad.isBlank()) {
                return 100;
            }
            return Integer.parseInt(maxLoad);
        } catch (Exception ignore) {
            return 100;
        }
    }

    /**
     * 将服务类型统一成 balance handler 侧的历史约定：scene/login/central/gate/balance。
     */
    private String resolveServerType(String serviceName, ServiceInstance ins) {
        String fromMeta = ins.getMetadata("serverType");
        if (fromMeta != null && !fromMeta.isBlank()) {
            return normalizeServerType(fromMeta);
        }
        return normalizeServerType(serviceName);
    }

    private String normalizeServerType(String raw) {
        String s = raw.trim();
        // 例如：SCENE_SERVER -> scene
        s = s.replace("_SERVER", "");
        s = s.replace("-server", "");
        s = s.replace("-SERVER", "");
        s = s.replace("_server", "");
        s = s.replace('-', '_');
        s = s.toLowerCase();
        // 例如：scene_server -> scene
        if (s.endsWith("_server")) {
            s = s.substring(0, s.length() - "_server".length());
        }
        return s;
    }

    /**
     * 添加服务器
     */
    public boolean addServer(ServerInfo serverInfo) {
        if (servers.containsKey(serverInfo.getServerId())) {
            LOGGER.warn("Server {} already exists, updating", serverInfo.getServerId());
        }

        servers.put(serverInfo.getServerId(), serverInfo);
        LOGGER.info("Added server: {} ({})", serverInfo.getServerName(), serverInfo.getServerId());
        return true;
    }

    /**
     * 移除服务器
     */
    public boolean removeServer(long serverId) {
        ServerInfo serverInfo = servers.remove(serverId);
        if (serverInfo != null) {
            LOGGER.info("Removed server: {} ({})", serverInfo.getServerName(), serverId);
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
            LOGGER.warn("Server {} not found for status update", serverId);
            return false;
        }

        if (statusUpdate.containsKey("load")) {
            try {
                int load = Integer.parseInt(statusUpdate.get("load").toString());
                serverInfo.setCurrentLoad(load);
            } catch (Exception e) {
                LOGGER.error("Invalid load value for server {}: {}", serverId, statusUpdate.get("load"));
            }
        }

        if (statusUpdate.containsKey("status")) {
            serverInfo.setStatus(statusUpdate.get("status").toString());
        }

        serverInfo.setLastHeartbeatTime(System.currentTimeMillis());
        LOGGER.debug("Updated status for server: {}", serverId);
        return true;
    }

    public ServerInfo getServerInfo(long serverId) {
        return servers.get(serverId);
    }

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

    public Map<String, Object> getServerHealthStatus(long serverId) {
        ServerInfo serverInfo = servers.get(serverId);
        if (serverInfo == null) {
            return null;
        }

        long timeSinceLastHeartbeat = System.currentTimeMillis() - serverInfo.getLastHeartbeatTime();
        boolean isHealthy = "running".equals(serverInfo.getStatus()) && timeSinceLastHeartbeat < 30000;

        return Map.of(
            "serverId", serverInfo.getServerId(),
            "serverType", serverInfo.getServerType(),
            "status", serverInfo.getStatus(),
            "healthy", isHealthy,
            "loadPercentage", serverInfo.getLoadPercentage(),
            "timeSinceLastHeartbeat", timeSinceLastHeartbeat);
    }

    public List<Map<String, Object>> getAllServerStatus() {
        List<Map<String, Object>> serverStatusList = new ArrayList<>();
        for (ServerInfo serverInfo : servers.values()) {
            serverStatusList.add(getServerStatus(serverInfo.getServerId()));
        }
        return serverStatusList;
    }

    public List<ServerInfo> getAllServers() {
        return new ArrayList<>(servers.values());
    }

    public List<Map<String, Object>> getServersByType(String serverType) {
        List<Map<String, Object>> serverList = new ArrayList<>();
        for (ServerInfo serverInfo : servers.values()) {
            if (serverType.equals(serverInfo.getServerType())) {
                serverList.add(getServerStatus(serverInfo.getServerId()));
            }
        }
        return serverList;
    }

    public Map<String, Object> getLeastLoadedServer() {
        ServerInfo leastLoadedServer = null;
        int minLoad = Integer.MAX_VALUE;

        for (ServerInfo serverInfo : servers.values()) {
            if ("running".equals(serverInfo.getStatus())
                && serverInfo.getCurrentLoad() < minLoad
                && serverInfo.getCurrentLoad() < serverInfo.getMaxLoad()) {
                minLoad = serverInfo.getCurrentLoad();
                leastLoadedServer = serverInfo;
            }
        }

        return leastLoadedServer != null ? getServerStatus(leastLoadedServer.getServerId()) : null;
    }

    public Map<String, Object> getLeastLoadedServerByType(String serverType) {
        ServerInfo leastLoadedServer = null;
        int minLoad = Integer.MAX_VALUE;

        for (ServerInfo serverInfo : servers.values()) {
            if (serverType.equals(serverInfo.getServerType())
                && "running".equals(serverInfo.getStatus())
                && serverInfo.getCurrentLoad() < minLoad
                && serverInfo.getCurrentLoad() < serverInfo.getMaxLoad()) {
                minLoad = serverInfo.getCurrentLoad();
                leastLoadedServer = serverInfo;
            }
        }

        return leastLoadedServer != null ? getServerStatus(leastLoadedServer.getServerId()) : null;
    }

    /**
     * 获取活跃连接数（示例/占位）
     */
    public int getActiveConnectionCount() {
        return 42;
    }

    public int getTotalServerCount() {
        return servers.size();
    }

    public long getStartTime() {
        return startTime;
    }
}
