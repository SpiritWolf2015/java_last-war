package com.gzc.just.play.last.war.common.registry.nacos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.function.Consumer;

import com.alibaba.nacos.api.exception.NacosException;
import com.alibaba.nacos.api.naming.NamingFactory;
import com.alibaba.nacos.api.naming.NamingService;
import com.alibaba.nacos.api.naming.listener.EventListener;
import com.alibaba.nacos.api.naming.pojo.Instance;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalActorRuntime;
import com.gzc.just.play.last.war.common.actor.ProcessStateChannel;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.compat.Environment;
import com.gzc.just.play.last.war.common.config.ServerConfig;
import com.gzc.just.play.last.war.common.config.ServerConfigXml;
import com.gzc.just.play.last.war.common.config.StartupComponent;
import com.gzc.just.play.last.war.common.distributed.ServiceInstance;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;
import com.gzc.just.play.last.war.common.share.util.EnvironmentUtils;

/**
 * Nacos服务发现实现。
 *
 * <p>订阅登记表与 Nacos 监听器表由唯一 {@code vt-nacos-discovery-state-} 命令通道线程串行读写：
 * 启动线程 / 关闭线程 / Nacos 订阅回调线程只投递具名命令，SHALL NOT 就地写进程级状态。
 * {@code NamingService} 在装配期由 {@link #configure(ServerConfig)} 一次性发布，运行期只读。
 */
public class NacosServiceDiscovery implements ServiceDiscovery, NacosDiscoveryStateSink {

    private static final Logger LOGGER = LoggerFactory.getLogger(NacosServiceDiscovery.class);

    /** 唯一的发现状态 owner 命令通道。 */
    private final ProcessStateChannel stateChannel = new ProcessGlobalActorRuntime("nacos-discovery-state");

    /** 业务回调：serviceName -> consumers，仅在 owner 线程内读写。 */
    private final Map<String, List<Consumer<List<ServiceInstance>>>> consumers = new HashMap<>();

    /** Nacos 事件监听器：serviceName -> EventListener，仅在 owner 线程内读写。 */
    private final Map<String, EventListener> nacosListeners = new HashMap<>();

    private NamingService namingService;

    private Environment environment;

    private String serverAddr;

    private String namespace;

    private String group;

    private boolean enabled;

    /**
     * all-in-one / 单机开发时可使用该 IP 覆盖 Nacos 中实例 IP（用于本机 127.0.0.1 互联）。
     * 生产环境默认不启用覆盖；会直接使用 Nacos 返回的 instance.ip。
     */
    private String nacosRegisterIp;

    /** 构造发现客户端并启动唯一的 owner 命令通道。 */
    public NacosServiceDiscovery() {
        stateChannel.start();
    }

    /**
     * 显式注入 Nacos 连接配置，替代容器对字段的隐式注入。
     *
     * @param config 启动配置快照
     */
    public void configure(ServerConfig config) {
        ServerConfigXml xml = StartupComponent.create().serverConfigXml();
        this.environment = new Environment();
        this.serverAddr = xml.nacosServerAddr(config);
        this.namespace = xml.textConfig(config, "spring.cloud.nacos.discovery.namespace", "");
        this.group = xml.textConfig(config, "spring.cloud.nacos.discovery.group", "DEFAULT_GROUP");
        this.enabled = xml.boolConfig(config, "spring.cloud.nacos.discovery.enabled", true);
        this.nacosRegisterIp = xml.nacosRegisterIp(config);
        try {
            initNamingService();
        } catch (NacosException e) {
            throw new IllegalStateException("Failed to initialize Nacos naming service", e);
        }
    }

    /** 装配期一次性发布 NamingService，运行期只读。 */
    private void initNamingService() throws NacosException {
        if (!enabled) {
            throw new IllegalStateException(
                "Nacos service discovery is disabled, but this project requires Nacos in all environments.");
        }

        if (namingService == null) {
            Properties properties = new Properties();
            properties.put("serverAddr", serverAddr);
            if (namespace != null && !namespace.isEmpty()) {
                properties.put("namespace", namespace);
            }
            namingService = NamingFactory.createNamingService(properties);
            LOGGER.info("Nacos naming service initialized for discovery: serverAddr={}, namespace={}", serverAddr,
                namespace);
        }
    }

    @Override
    public List<ServiceInstance> getInstances(String serviceName) throws Exception {
        List<Instance> instances = namingService.getAllInstances(serviceName, group);
        return convertInstances(instances);
    }

    @Override
    public List<ServiceInstance> getHealthyInstances(String serviceName) throws Exception {
        List<Instance> instances = namingService.selectInstances(serviceName, group, true);
        return convertInstances(instances);
    }

    @Override
    public void subscribe(String serviceName, Consumer<List<ServiceInstance>> listener) throws Exception {
        // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：启动 / 连接线程 → 发现状态 owner 线程
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new SubscribeServiceCommand(this, serviceName, listener));
    }

    @Override
    public void unsubscribe(String serviceName) throws Exception {
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new UnsubscribeServiceCommand(this, serviceName));
    }

    /**
     * 关闭 Nacos 发现客户端，由启动壳关闭时显式调用。
     */
    @Override
    public void close() {
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, new CloseDiscoveryCommand(this));
        stateChannel.shutdown();
    }

    @Override
    public void subscribeInOwnerThread(String serviceName, Consumer<List<ServiceInstance>> listener)
        throws NacosException {
        initNamingService();

        // 支持同一个 serviceName 多个订阅者：避免 all-in-one 里互相覆盖导致部分模块收不到回调
        List<Consumer<List<ServiceInstance>>> list = consumers.get(serviceName);
        if (list == null) {
            list = new ArrayList<>();
            consumers.put(serviceName, list);
        }
        if (!list.contains(listener)) {
            list.add(listener);
        }

        // 只在第一次订阅该 serviceName 时，向 Nacos 注册一个底层 listener，事件到来后扇出给所有业务 consumer
        if (!nacosListeners.containsKey(serviceName)) {
            EventListener nacosListener = new ServiceChangeEventListener(this, serviceName);

            namingService.subscribe(serviceName, group, nacosListener);
            nacosListeners.put(serviceName, nacosListener);
            LOGGER.info("Subscribed to service: {}", serviceName);
        }
    }

    @Override
    public void unsubscribeInOwnerThread(String serviceName) throws NacosException {
        initNamingService();

        EventListener nacosListener = nacosListeners.remove(serviceName);
        if (nacosListener != null) {
            namingService.unsubscribe(serviceName, group, nacosListener);
        }
        consumers.remove(serviceName);
    }

    @Override
    public void dispatchInstancesInOwnerThread(String serviceName, List<ServiceInstance> instances) {
        List<Consumer<List<ServiceInstance>>> callbacks = consumers.get(serviceName);
        if (callbacks != null) {
            for (Consumer<List<ServiceInstance>> cb : callbacks) {
                try {
                    cb.accept(instances);
                } catch (Exception e) {
                    LOGGER.warn("Consumer callback failed for service: {}", serviceName, e);
                }
            }
        }
    }

    @Override
    public void closeInOwnerThread() {
        if (namingService != null) {
            try {
                // 尝试取消所有订阅
                for (Map.Entry<String, EventListener> e : nacosListeners.entrySet()) {
                    try {
                        namingService.unsubscribe(e.getKey(), group, e.getValue());
                    } catch (Exception ignore) {
                        // ignore
                    }
                }
                nacosListeners.clear();
                consumers.clear();

                namingService.shutDown();
                LOGGER.info("Nacos discovery service closed");
            } catch (Exception e) {
                LOGGER.error("Error closing Nacos discovery service", e);
            }
        }
    }

    /** 把 Nacos 实例列表转换为服务实例列表（显式循环，避免方法引用生成合成方法）。 */
    List<ServiceInstance> convertInstances(List<Instance> instances) {
        List<ServiceInstance> result = new ArrayList<>();
        for (Instance instance : instances) {
            result.add(convertToServiceInstance(instance));
        }
        return result;
    }

    /** 把实例变更扇出命令投递到 owner 线程，SHALL NOT 在 Nacos 回调线程就地读登记表。 */
    void dispatchInstances(String serviceName, List<ServiceInstance> instances) {
        stateChannel.submit(ThreadDispatchRoute.PROCESS_TO_IO,
            new DispatchInstancesCommand(this, serviceName, List.copyOf(instances)));
    }

    private boolean shouldOverrideInstanceHost() {
        return environment != null && EnvironmentUtils.supportsAllInOneMode(environment);
    }

    /**
     * 将Nacos Instance转换为ServiceInstance
     */
    private ServiceInstance convertToServiceInstance(Instance instance) {
        ServiceInstance serviceInstance = new ServiceInstance();
        serviceInstance.setInstanceId(instance.getInstanceId());
        serviceInstance.setServiceName(instance.getServiceName());

        // dev-all-in-one/all-in-one：允许用配置覆盖，便于单机多进程用 127.0.0.1 互联。
        // 其它环境：必须使用 Nacos 返回的实际 instance.ip。
        if (shouldOverrideInstanceHost() && nacosRegisterIp != null && !nacosRegisterIp.isBlank()) {
            serviceInstance.setHost(nacosRegisterIp);
        } else {
            serviceInstance.setHost(instance.getIp());
        }

        serviceInstance.setPort(instance.getPort());
        serviceInstance.setScheme("tcp");
        serviceInstance.setMetadata(instance.getMetadata());
        return serviceInstance;
    }
}
