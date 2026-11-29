package com.gzc.just.play.last.war.robotclient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.distributed.ServiceInstance;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;

/**
 * Nacos 服务发现监听器
 *
 * 目标：机器人客户端不再通过配置 sleep / 静态 host:port 盲连。
 * 统一依赖 Nacos，且只在实例 metadata 中 tcpReady=true 后才允许发起 TCP 连接。
 */
public class NacosServiceWatcher implements ProcessService {
    private static final Logger LOGGER = LoggerFactory.getLogger(NacosServiceWatcher.class);

    @Inject
    ServiceDiscovery serviceDiscovery;

    /**
     * key: serviceName（服务名）
     * value: tcpReady 的实例列表（已做排序，保证选择稳定）
     */
    private final Map<String, List<ServiceInstance>> readyInstances = new ConcurrentHashMap<>();

    /**
     * 每个 service 一个锁，用于 awaitTcpReady 的 wait/notify
     */
    private final Map<String, Object> serviceLocks = new ConcurrentHashMap<>();

    /** 启动标志：启动线程与 Nacos 订阅回调线程均可能读写，属跨线程发布，保留 volatile。 */
    private volatile boolean started = false;

    /** 显式注入服务发现客户端，由装配入口调用。 */
    public void configure(ServiceDiscovery serviceDiscovery) {
        this.serviceDiscovery = serviceDiscovery;
    }

    public void start() {
        if (started) {
            LOGGER.warn("NacosServiceWatcher is already started");
            return;
        }
        started = true;

        try {
            subscribeAndRefresh(RobotClientConsts.SERVICE_LOGIN);
            subscribeAndRefresh(RobotClientConsts.SERVICE_GATE);
            subscribeAndRefresh(RobotClientConsts.SERVICE_BALANCE);
            LOGGER.info("NacosServiceWatcher started, subscribed to: {}, {}, {}",
                RobotClientConsts.SERVICE_LOGIN, RobotClientConsts.SERVICE_GATE,
                RobotClientConsts.SERVICE_BALANCE);
        } catch (Exception e) {
            started = false;
            throw new IllegalStateException("Failed to start NacosServiceWatcher", e);
        }
    }

    public void stop() {
        if (!started) {
            return;
        }
        started = false;

        try {
            unsubscribeQuietly(RobotClientConsts.SERVICE_LOGIN);
            unsubscribeQuietly(RobotClientConsts.SERVICE_GATE);
            unsubscribeQuietly(RobotClientConsts.SERVICE_BALANCE);
        } finally {
            readyInstances.clear();
        }

        LOGGER.info("NacosServiceWatcher stopped");
    }

    public ServiceInstance awaitTcpReady(String serviceName, long timeoutMs) {
        if (!started) {
            throw new IllegalStateException("NacosServiceWatcher is not started");
        }
        if (timeoutMs <= 0) {
            throw new IllegalArgumentException("timeoutMs must be > 0");
        }

        long deadline = System.currentTimeMillis() + timeoutMs;
        Object lock = lockOf(serviceName);

        while (true) {
            ServiceInstance current = pickFirstReady(serviceName);
            if (current != null) {
                return current;
            }

            long remaining = deadline - System.currentTimeMillis();
            if (remaining <= 0) {
                throw new IllegalStateException(
                    "No tcpReady instances found for service: " + serviceName + " within " + timeoutMs + "ms");
            }

            synchronized (lock) {
                // 拿到锁之后再做一次双重检查
                current = pickFirstReady(serviceName);
                if (current != null) {
                    return current;
                }
                try {
                    lock.wait(Math.min(remaining, 1000));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("Interrupted while waiting for tcpReady instances: " + serviceName,
                        e);
                }
            }
        }
    }

    public String getLoginServerHost() {
        ServiceInstance instance = requireFirstReady(RobotClientConsts.SERVICE_LOGIN);
        return instance.getHost();
    }

    public int getLoginServerPort() {
        ServiceInstance instance = requireFirstReady(RobotClientConsts.SERVICE_LOGIN);
        return instance.getPort();
    }

    public String getGateServerHost() {
        ServiceInstance instance = requireFirstReady(RobotClientConsts.SERVICE_GATE);
        return instance.getHost();
    }

    public int getGateServerPort() {
        ServiceInstance instance = requireFirstReady(RobotClientConsts.SERVICE_GATE);
        return instance.getPort();
    }

    private void subscribeAndRefresh(String serviceName) throws Exception {
        Objects.requireNonNull(serviceName, "serviceName");

        serviceDiscovery.subscribe(serviceName, new InstanceUpdateListener(this, serviceName));

        // 立即拉一次健康实例，避免首次订阅但无回调时无法启动
        List<ServiceInstance> healthy = serviceDiscovery.getHealthyInstances(serviceName);
        onInstancesUpdate(serviceName, healthy);
    }

    private void unsubscribeQuietly(String serviceName) {
        try {
            serviceDiscovery.unsubscribe(serviceName);
        } catch (Exception e) {
            LOGGER.debug("Failed to unsubscribe service {}: {}", serviceName, e.getMessage());
        }
    }

    void onInstancesUpdate(String serviceName, List<ServiceInstance> instances) {
        if (!started) {
            return;
        }

        List<ServiceInstance> ready = new ArrayList<>();
        List<ServiceInstance> source = instances == null ? List.<ServiceInstance>of() : instances;
        for (ServiceInstance instance : source) {
            if (isTcpReady(instance)) {
                ready.add(instance);
            }
        }
        ready.sort(new ServiceInstanceIdComparator());

        readyInstances.put(serviceName, ready);

        if (LOGGER.isDebugEnabled()) {
            LOGGER.debug("Service {} tcpReady instances updated: count={}", serviceName, ready.size());
        }

        Object lock = lockOf(serviceName);
        synchronized (lock) {
            lock.notifyAll();
        }
    }

    private boolean isTcpReady(ServiceInstance instance) {
        if (instance == null) {
            return false;
        }
        String tcpReady = instance.getMetadata("tcpReady");
        return "true".equalsIgnoreCase(tcpReady);
    }

    private ServiceInstance pickFirstReady(String serviceName) {
        List<ServiceInstance> list = readyInstances.get(serviceName);
        if (list == null || list.isEmpty()) {
            return null;
        }
        return list.get(0);
    }

    private ServiceInstance requireFirstReady(String serviceName) {
        ServiceInstance instance = pickFirstReady(serviceName);
        if (instance == null) {
            throw new IllegalStateException("No tcpReady instances currently available for service: " + serviceName);
        }
        return instance;
    }

    private Object lockOf(String serviceName) {
        return serviceLocks.computeIfAbsent(serviceName, new LockAllocator());
    }
}
