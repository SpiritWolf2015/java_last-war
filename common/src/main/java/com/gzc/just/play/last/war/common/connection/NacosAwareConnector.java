package com.gzc.just.play.last.war.common.connection;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.inject.Inject;

import io.netty.channel.Channel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalActorRuntime;
import com.gzc.just.play.last.war.common.actor.ProcessStateChannel;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.distributed.ServiceInstance;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;

/**
 * Nacos感知的连接器基类
 * 订阅Nacos服务发现，等待依赖服务TCP就绪后再建立连接。
 *
 * <p>实例缓存、目标实例、连接钩子标记与限频表由唯一 owner 命令通道串行读写：
 * 启动线程、Nacos 订阅回调线程、Netty 连接回调线程与关闭线程只投递具名命令。
 */
public abstract class NacosAwareConnector implements NacosConnectorStateSink {

    protected static final Logger LOGGER = LoggerFactory.getLogger(NacosAwareConnector.class);

    @Inject
    protected ServiceDiscovery serviceDiscovery;

    /**
     * 本角色专属的连接管理器。
     *
     * 由子类通过构造器传入（各模块 {@code @Bean} + {@code @Qualifier}）：基类在 common 里，
     * 无法写死某个 qualifier；且 all-in-one 下每个角色必须拿自己的那一份。
     */
    protected final ServerConnectionManager connectionManager;

    /** 连接器状态的唯一 owner 命令通道。 */
    private final ProcessStateChannel stateChannel = new ProcessGlobalActorRuntime("nacos-connector-state");

    protected NacosAwareConnector(ServerConnectionManager connectionManager) {
        this.connectionManager = connectionManager;
        stateChannel.start();
    }

    protected boolean nacosEnabled;

    // 已连接的服务实例缓存，仅在 owner 线程内读写
    protected final Map<String, ServiceInstance> connectedInstances = new HashMap<>();

    // 期望连接的实例（由订阅回调更新）；用于 onConnected 时拿到“最新目标实例”
    protected final Map<String, ServiceInstance> desiredInstances = new HashMap<>();

    // 避免重复注册 onConnected 回调导致多次触发
    private final Map<String, Boolean> onConnectedHookInstalled = new HashMap<>();

    // 限频：避免依赖服务未 tcpReady 时刷屏
    private final Map<String, Long> lastNoReadyLogMs = new HashMap<>();

    /**
     * 初始化连接（强制 Nacos）
     * 所有环境必须使用 Nacos；不再支持静态配置模式。
     */
    protected void initializeConnections() {
        LOGGER.info("Initializing connections, nacosEnabled={}", nacosEnabled);

        if (!nacosEnabled) {
            throw new IllegalStateException(
                "Nacos discovery is disabled, but this project requires Nacos in all environments. " +
                    "Please enable: spring.cloud.nacos.discovery.enabled=true");
        }
        if (serviceDiscovery == null) {
            throw new IllegalStateException("Nacos is enabled but ServiceDiscovery bean is missing. " +
                "Please check Nacos dependencies / component scan / Spring context.");
        }

        initializeWithNacos();
    }

    /**
     * 使用Nacos初始化连接
     */
    protected void initializeWithNacos() {
        LOGGER.info("Initializing connections with Nacos service discovery");
        // 获取需要连接的服务列表
        Map<String, ConnectionServerType> dependencies = getDependencies();

        for (Map.Entry<String, ConnectionServerType> entry : dependencies.entrySet()) {
            String serviceName = entry.getKey();
            ConnectionServerType serverType = entry.getValue();

            try {
                // 订阅服务变更
                serviceDiscovery.subscribe(serviceName,
                    new ServiceInstanceChangeConsumer(this, serviceName, serverType));
                LOGGER.info("Subscribed to service: {}", serviceName);

                // 立即获取一次健康实例，确保首次就能建立连接
                List<com.gzc.just.play.last.war.common.distributed.ServiceInstance> healthyInstances =
                    serviceDiscovery.getHealthyInstances(serviceName);
                if (healthyInstances != null && !healthyInstances.isEmpty()) {
                    handleServiceInstancesChange(serviceName, serverType, healthyInstances);
                } else {
                    // 启动早期依赖服务可能尚未注册到 Nacos：这里不应打 ERROR，后续订阅回调会继续处理
                    LOGGER.info(
                        "No healthy instances found for service: {} during initialization (will wait for subscribe updates)",
                        serviceName);
                }
            } catch (Exception e) {
                LOGGER.error("Failed to subscribe or fetch instances for service: {}", serviceName, e);
            }
        }

        // 启动心跳检测
        connectionManager.startHeartbeat();
    }

    /**
     * 获取依赖的服务映射
     * key: 服务名称（Nacos中的服务名）
     * value: ServerType（连接管理器中的服务类型）
     */
    protected abstract Map<String, ConnectionServerType> getDependencies();

    /** 供各服务器的业务代码发送消息（如 SceneServer 向 CentralServer 请求配置） */
    public ServerConnectionManager getConnectionManager() {
        return connectionManager;
    }

    /**
     * 处理服务实例变更
     */
    protected void handleServiceInstancesChange(String serviceName,
        ConnectionServerType serverType,
        List<ServiceInstance> instances) {
        // @ThreadDispatch(ThreadDispatchRoute.PROCESS_TO_IO)：Nacos 订阅回调线程 → 连接器状态 owner 线程
        stateChannel.submit(ThreadDispatchRoute.PROCESS_TO_IO,
            new ServiceInstancesChangeCommand(this, serviceName, serverType, List.copyOf(instances)));
    }

    @Override
    public void onServiceInstancesChangeInOwnerThread(String serviceName,
        ConnectionServerType serverType,
        List<ServiceInstance> instances) {
        LOGGER.debug("Service {} instances changed, count={}", serviceName, instances.size());

        // 过滤TCP就绪的实例
        List<ServiceInstance> readyInstances = new ArrayList<>();
        for (ServiceInstance candidate : instances) {
            if (isTcpReady(candidate)) {
                readyInstances.add(candidate);
            }
        }

        if (readyInstances.isEmpty()) {
            // 实例存在但都未标记 tcpReady=true：通常是被依赖服务尚未完成 TCP bind + 手工注册，
            // 或者被 Spring Cloud 自动注册覆盖了元数据（all-in-one 场景最常见）。
            logNoTcpReady(serviceName, instances);
            return;
        }

        // 选择第一个就绪实例（可以扩展为负载均衡策略）
        ServiceInstance instance = readyInstances.get(0);

        // 检查是否已经连接到该实例
        ServiceInstance connected = connectedInstances.get(serviceName);
        if (connected != null && connected.equals(instance)) {
            LOGGER.debug("Already connected to service instance: {}", instance);
            return;
        }

        // 建立新连接
        connectToInstance(serviceName, serverType, instance);
    }

    private void logNoTcpReady(String serviceName, List<ServiceInstance> instances) {
        long now = System.currentTimeMillis();
        Long last = lastNoReadyLogMs.get(serviceName);
        if (last != null && now - last < 5000) {
            return;
        }
        lastNoReadyLogMs.put(serviceName, now);

        int count = instances == null ? 0 : instances.size();
        String sample = "";
        if (instances != null && !instances.isEmpty()) {
            int limit = Math.min(3, instances.size());
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < limit; i++) {
                ServiceInstance si = instances.get(i);
                Map<String, String> md = si.getMetadata();
                sb.append("{host=")
                    .append(si.getHost())
                    .append(",port=")
                    .append(si.getPort())
                    .append(",tcpReady=")
                    .append(md == null ? null : md.get("tcpReady"))
                    .append(",metadata=")
                    .append(md)
                    .append("}");
                if (i < limit - 1) {
                    sb.append(", ");
                }
            }
            sample = sb.toString();
        }

        LOGGER.info("No TCP-ready instances found for service: {} (instances={}, sample={})", serviceName, count,
            sample);
    }

    /**
     * 检查服务实例是否 TCP 就绪。
     *
     * <p>严格规则：metadata 中必须存在 key 为 "tcpReady" 且 value 为 "true"，否则视为未就绪。</p>
     */
    protected boolean isTcpReady(ServiceInstance instance) {

        Map<String, String> metadata = instance.getMetadata();
        if (metadata == null || metadata.isEmpty()) {
            return false;
        }
        return "true".equals(metadata.get("tcpReady"));
    }

    /**
     * 连接到服务实例
     */
    protected void connectToInstance(String serviceName,
        ConnectionServerType serverType,
        ServiceInstance instance) {
        LOGGER.info("Connecting to service instance: serviceName={}, host={}, port={}",
            serviceName, instance.getHost(), instance.getPort());

        // 记录最新目标实例（可能随 Nacos 变更而变化）
        desiredInstances.put(serviceName, instance);

        boolean firstHook = !onConnectedHookInstalled.containsKey(serviceName);
        if (firstHook) {
            onConnectedHookInstalled.put(serviceName, Boolean.TRUE);
        }

        // 注册服务器配置（连接建立由 ServerConnectionManager 的状态机驱动）
        connectionManager.registerServerConfig(
            serverType,
            new ServerConfig(instance.getHost(), instance.getPort()),
            firstHook ? new OnConnectedHook(this, serviceName, serverType, instance) : null);
    }

    /**
     * 连接建立成功后的回调钩子，子类可重写（例如：连接到某服务后发送注册包）
     */
    protected void onConnected(String serviceName,
        ConnectionServerType serverType,
        ServiceInstance instance,
        Channel channel) {
        // 默认空实现，由子类按需覆写
    }

    /** 连接建立回调的实际处理：由 OnConnectedHook 转发，只投递具名命令。 */
    void handleConnected(String serviceName,
        ConnectionServerType serverType,
        ServiceInstance instance,
        Channel channel) {
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new ConnectedHookCommand(this, serviceName, serverType, instance, channel));
    }

    @Override
    public void onConnectedInOwnerThread(String serviceName,
        ConnectionServerType serverType,
        ServiceInstance instance,
        Channel channel) {
        ServiceInstance latest = desiredInstances.getOrDefault(serviceName, instance);
        connectedInstances.put(serviceName, latest);
        LOGGER.info("Successfully connected to service: {}", serviceName);
        try {
            onConnected(serviceName, serverType, latest, channel);
        } catch (Exception e) {
            LOGGER.error("onConnected hook failed: serviceName={}, serverType={}", serviceName, serverType, e);
        }
    }

    /**
     * 关闭连接
     */
    protected void shutdownConnections() {
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, new ShutdownConnectorCommand(this));
        stateChannel.shutdown();
    }

    @Override
    public void shutdownInOwnerThread() {
        LOGGER.info("Shutting down connections...");

        if (serviceDiscovery != null) {
            // 取消订阅所有服务
            Map<String, ConnectionServerType> dependencies = getDependencies();
            for (String svcName : dependencies.keySet()) {
                try {
                    serviceDiscovery.unsubscribe(svcName);
                    LOGGER.info("Unsubscribed from service: {}", svcName);
                } catch (Exception e) {
                    LOGGER.error("Failed to unsubscribe from service: {}", svcName, e);
                }
            }
        }

        // 停止心跳
        connectionManager.stopHeartbeat();

        // 关闭所有连接
        connectionManager.shutdownAll();

        connectedInstances.clear();
        desiredInstances.clear();
        onConnectedHookInstalled.clear();

        LOGGER.info("Connections shutdown completed");
    }
}
