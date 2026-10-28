package com.gzc.just.play.last.war.common.share.distributed;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import com.gzc.just.play.last.war.common.thread.VirtualExecutors;

import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.net.InetAddress;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;


/**
 * 服务器注册表
 * 负责服务器实例的注册与发现
 */
@Component
@ConditionalOnClass(RedisConnectionFactory.class)
@ConditionalOnProperty(name = "allinone.enable-redis", havingValue = "true", matchIfMissing = true)
public class ServerRegistry {

    private static final Logger log = LoggerFactory.getLogger(ServerRegistry.class);

    private final RedisTemplate<String, Object> redisTemplate;
    
    @Autowired(required = false)
    public ServerRegistry(RedisTemplate<String, Object> redisTemplate) {
        this.redisTemplate = redisTemplate;
    }
    
    @Value("${spring.application.name:default-service}")
    private String currentServiceName;
    
    @Value("${server.port:8080}")
    private int currentPort;
    
    // 服务器信息缓存
    private final Map<String, List<ServerInstance>> serviceCache = new ConcurrentHashMap<>();
    
    // 当前服务器实例
    private ServerInstance currentInstance;

    // 定时任务调度器（虚拟线程版，禁止使用 Spring 的定时注解）

    private ScheduledExecutorService scheduler;
    private ScheduledFuture<?> refreshTask;
    private ScheduledFuture<?> heartbeatTask;

    
    // Redis 键前缀
    private static final String SERVER_REGISTRY_KEY = "server_registry:";
    private static final String HEALTH_CHECK_KEY = "health_check:";
    
    /**
     * 初始化
     */
    @PostConstruct
    public void init() {
        // 如果 redisTemplate 为 null,跳过初始化
        if (redisTemplate == null) {
            log.info("Redis is not available, skipping ServerRegistry initialization");
            return;
        }
        
        try {
            log.info("Initializing server registry for service: {}", currentServiceName);
            
            // 创建当前服务器实例
            String host = InetAddress.getLocalHost().getHostAddress();
            String instanceId = currentServiceName + "-" + host + "-" + currentPort;
            currentInstance = new ServerInstance(
                    instanceId, currentServiceName, host, currentPort,
                    new HashMap<>()
            );
            currentInstance.setRegistrationTime(System.currentTimeMillis());
            
            // 注册当前服务
            registerService(currentInstance);
            
            // 初始化已加载的服务信息
            refreshServiceCache();

            // 启动后台定时任务
            scheduler = VirtualExecutors.newVirtualScheduledExecutor("server-registry");
            refreshTask = scheduler.scheduleAtFixedRate(this::refreshServiceCache, 30_000, 30_000, TimeUnit.MILLISECONDS);
            heartbeatTask = scheduler.scheduleAtFixedRate(this::sendHealthCheck, 10_000, 10_000, TimeUnit.MILLISECONDS);

            log.info("Registered current service: {} - {}:{}", 
                    currentServiceName, host, currentPort);

        } catch (Exception e) {
            log.error("Error initializing server registry", e);
        }
    }

    @PreDestroy
    public void destroy() {
        if (refreshTask != null) {
            refreshTask.cancel(false);
            refreshTask = null;
        }
        if (heartbeatTask != null) {
            heartbeatTask.cancel(false);
            heartbeatTask = null;
        }
        if (scheduler != null) {
            scheduler.shutdownNow();
            scheduler = null;
        }
    }

    
    /**
     * 注册服务
     */
    public void registerService(ServerInstance instance) {
        if (redisTemplate == null) {
            return;
        }
        
        String key = SERVER_REGISTRY_KEY + instance.getServiceName() + ":" + instance.getInstanceId();
        
        // 构建服务器信息
        Map<String, Object> serviceInfo = new HashMap<>();
        serviceInfo.put("instanceId", instance.getInstanceId());
        serviceInfo.put("serviceName", instance.getServiceName());
        serviceInfo.put("host", instance.getHost());
        serviceInfo.put("port", instance.getPort());
        serviceInfo.put("metadata", instance.getMetadata());
        serviceInfo.put("registrationTime", instance.getRegistrationTime());
        serviceInfo.put("lastHeartbeat", System.currentTimeMillis());
        
        // 保存到 Redis（带 TTL）
        redisTemplate.opsForHash().putAll(key, serviceInfo);
        redisTemplate.expire(key, 90, java.util.concurrent.TimeUnit.SECONDS); // TTL 90 秒
        
        log.info("Registered service instance: {}", instance.getInstanceId());
    }
    
    /**
     * 注销服务
     */
    public void deregisterService(String serviceName, String instanceId) {
        if (redisTemplate == null) {
            return;
        }
        
        String key = SERVER_REGISTRY_KEY + serviceName + ":" + instanceId;
        redisTemplate.delete(key);
        
        // 从缓存中移除
        List<ServerInstance> instances = serviceCache.get(serviceName);
        if (instances != null) {
            instances.removeIf(instance -> instance.getInstanceId().equals(instanceId));
        }
        
        log.info("Deregistered service instance: {}", instanceId);
    }
    
    /**
     * 周期性刷新服务缓存
     */
    public void refreshServiceCache() {

        if (redisTemplate == null) {
            return;
        }
        
        try {
            // 扫描所有服务键
            Set<String> keys = redisTemplate.keys(SERVER_REGISTRY_KEY + "*");
            if (keys == null || keys.isEmpty()) {
                return;
            }
            
            Map<String, List<ServerInstance>> newCache = new HashMap<>();
            
            for (String key : keys) {
                try {
                    Map<Object, Object> serviceData = redisTemplate.opsForHash().entries(key);
                    if (!serviceData.isEmpty()) {
                        // 解析服务信息
                        String serviceName = (String) serviceData.get("serviceName");
                        String instanceId = (String) serviceData.get("instanceId");
                        String host = (String) serviceData.get("host");
                        Integer port = (Integer) serviceData.get("port");
                        @SuppressWarnings("unchecked")
                        Map<String, String> metadata = (Map<String, String>) serviceData.get("metadata");
                        Long registrationTime = (Long) serviceData.get("registrationTime");
                        
                        ServerInstance instance = new ServerInstance(
                                instanceId,
                                serviceName,
                                host,
                                port,
                                metadata != null ? metadata : new HashMap<>()
                        );
                        if (registrationTime != null) {
                            instance.setRegistrationTime(registrationTime);
                        }
                        
                        newCache.computeIfAbsent(serviceName, k -> new ArrayList<>()).add(instance);
                    }
                } catch (Exception e) {
                    log.error("Error parsing service key: {}", key, e);
                }
            }
            
            // 更新缓存
            serviceCache.clear();
            serviceCache.putAll(newCache);
            
            log.debug("Refreshed service cache, total services: {}", newCache.size());
        } catch (Exception e) {
            log.error("Error refreshing service cache", e);
        }
    }
    
    /**
     * 获取服务实例列表
     */
    public List<ServerInstance> getInstances(String serviceName) {
        // 优先从本地缓存获取
        List<ServerInstance> instances = serviceCache.get(serviceName);
        if (instances != null && !instances.isEmpty()) {
            return new ArrayList<>(instances);
        }
        
        // 本地缓存没有时再从 Redis 获取
        refreshServiceCache();
        instances = serviceCache.get(serviceName);
        
        return instances != null ? new ArrayList<>(instances) : new ArrayList<>();
    }
    
    /**
     * 获取服务实例
     */
    public ServerInstance getInstance(String serviceName, String instanceId) {
        List<ServerInstance> instances = getInstances(serviceName);
        return instances.stream()
                .filter(instance -> instance.getInstanceId().equals(instanceId))
                .findFirst()
                .orElse(null);
    }
    
    /**
     * 发送健康心跳
     */
    public void sendHealthCheck() {

        if (redisTemplate == null) {
            return;
        }
        
        try {
            if (currentInstance == null) {
                return;
            }
            
            // 更新当前实例的心跳时间
            String key = SERVER_REGISTRY_KEY + currentInstance.getServiceName() + ":" + currentInstance.getInstanceId();
            redisTemplate.opsForHash().put(key, "lastHeartbeat", System.currentTimeMillis());
            redisTemplate.expire(key, 90, java.util.concurrent.TimeUnit.SECONDS);
            
            // 更新健康检查键
            String healthKey = HEALTH_CHECK_KEY + currentInstance.getServiceName() + ":" + currentInstance.getPort();
            redisTemplate.opsForValue().set(healthKey, System.currentTimeMillis());
            redisTemplate.expire(healthKey, 30, java.util.concurrent.TimeUnit.SECONDS);
            
            log.debug("Sent health check for: {}:{}", currentInstance.getServiceName(), currentInstance.getPort());
        } catch (Exception e) {
            log.error("Error sending health check", e);
        }
    }
    
    /**
     * 判断服务是否健康
     */
    public boolean isServiceHealthy(String serviceName, int port) {
        if (redisTemplate == null) {
            return true; // 没有 Redis 时默认健康
        }
        
        String key = HEALTH_CHECK_KEY + serviceName + ":" + port;
        Long lastHeartbeat = (Long) redisTemplate.opsForValue().get(key);
        
        if (lastHeartbeat == null) {
            return false;
        }
        
        // 30 秒内有心跳即视为健康
        return (System.currentTimeMillis() - lastHeartbeat) < 30000;
    }
    
    /**
     * 获取服务健康状态
     */
    public Map<String, Boolean> getServiceHealthStatus() {
        Map<String, Boolean> healthStatus = new HashMap<>();
        
        for (Map.Entry<String, List<ServerInstance>> entry : serviceCache.entrySet()) {
            String serviceName = entry.getKey();
            for (ServerInstance instance : entry.getValue()) {
                String key = serviceName + ":" + instance.getPort();
                boolean healthy = isServiceHealthy(serviceName, instance.getPort());
                healthStatus.put(key, healthy);
            }
        }
        
        return healthStatus;
    }
    
    /**
     * 获取服务统计信息
     */
    public Map<String, Object> getServiceStats() {
        Map<String, Object> stats = new HashMap<>();
        
        stats.put("totalServices", serviceCache.size());
        
        Map<String, Integer> serviceInstanceCount = new HashMap<>();
        for (Map.Entry<String, List<ServerInstance>> entry : serviceCache.entrySet()) {
            serviceInstanceCount.put(entry.getKey(), entry.getValue().size());
        }
        stats.put("serviceInstanceCount", serviceInstanceCount);
        
        // 统计健康状态
        Map<String, Boolean> healthStatus = getServiceHealthStatus();
        long healthyCount = healthStatus.values().stream().mapToLong(healthy -> healthy ? 1 : 0).sum();
        stats.put("healthyInstances", healthyCount);
        stats.put("totalInstances", healthStatus.size());
        
        return stats;
    }
    
    /**
     * 获取当前服务器实例
     */
    public ServerInstance getCurrentInstance() {
        return currentInstance;
    }
    
    /**
     * 按负载均衡策略选择一个服务实例
     */
    public ServerInstance selectInstance(String serviceName) {
        List<ServerInstance> instances = getInstances(serviceName);
        if (instances.isEmpty()) {
            return null;
        }
        
        // 简单随机选择
        return instances.get((int) (Math.random() * instances.size()));
    }
}