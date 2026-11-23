package com.gzc.just.play.last.war.common.registry.nacos;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import com.alibaba.nacos.api.exception.NacosException;
import com.alibaba.nacos.api.naming.NamingFactory;
import com.alibaba.nacos.api.naming.NamingService;
import com.alibaba.nacos.api.naming.listener.EventListener;
import com.alibaba.nacos.api.naming.pojo.Instance;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.compat.Environment;
import com.gzc.just.play.last.war.common.config.ServerConfig;
import com.gzc.just.play.last.war.common.config.ServerConfigXml;
import com.gzc.just.play.last.war.common.distributed.ServiceInstance;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;
import com.gzc.just.play.last.war.common.share.util.EnvironmentUtils;

/**
 * Nacos服务发现实现
 */
public class NacosServiceDiscovery implements ServiceDiscovery {

    private static final Logger LOGGER = LoggerFactory.getLogger(NacosServiceDiscovery.class);

    private NamingService namingService;

    /**
     * 业务回调：serviceName -> consumers
     *
     * <p>all-in-one 场景里同一进程会同时启动多个模块（gate/central/robot...），
     * 它们会对同一个 Nacos serviceName 发起订阅。如果这里只保存单个 consumer，后来的订阅会覆盖前者，
     * 造成某些模块（例如 NacosAwareConnector）收不到实例变更回调，最终表现为一直等待 tcpReady。</p>
     */
    private final Map<String, CopyOnWriteArrayList<Consumer<List<ServiceInstance>>>> consumers =
        new ConcurrentHashMap<>();

    /**
     * Nacos 事件监听器：serviceName -> EventListener
     * 注意：unsubscribe 必须传入 subscribe 时同一个 listener 实例。
     */
    private final Map<String, EventListener> nacosListeners = new ConcurrentHashMap<>();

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

    /**
     * 显式注入 Nacos 连接配置，替代容器对字段的隐式注入。
     *
     * @param config 启动配置快照
     */
    public void configure(ServerConfig config) {
        ServerConfigXml xml = new ServerConfigXml();
        this.environment = new Environment();
        this.serverAddr = xml.textConfig(config, "spring.cloud.nacos.discovery.server-addr", "127.0.0.1:8848");
        this.namespace = xml.textConfig(config, "spring.cloud.nacos.discovery.namespace", "");
        this.group = xml.textConfig(config, "spring.cloud.nacos.discovery.group", "DEFAULT_GROUP");
        this.enabled = xml.boolConfig(config, "spring.cloud.nacos.discovery.enabled", true);
        this.nacosRegisterIp = xml.textConfig(config, "nacos.service.register.ip", "127.0.0.1");
    }

    /**
     * 初始化Nacos命名服务
     */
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
        initNamingService();

        List<Instance> instances = namingService.getAllInstances(serviceName, group);
        return convertInstances(instances);
    }

    @Override
    public List<ServiceInstance> getHealthyInstances(String serviceName) throws Exception {
        initNamingService();

        List<Instance> instances = namingService.selectInstances(serviceName, group, true);
        return convertInstances(instances);
    }

    @Override
    public void subscribe(String serviceName, Consumer<List<ServiceInstance>> listener) throws Exception {
        initNamingService();

        // 支持同一个 serviceName 多个订阅者：避免 all-in-one 里互相覆盖导致部分模块收不到回调
        CopyOnWriteArrayList<Consumer<List<ServiceInstance>>> list = consumers.get(serviceName);
        if (list == null) {
            list = new CopyOnWriteArrayList<>();
            CopyOnWriteArrayList<Consumer<List<ServiceInstance>>> existing =
                consumers.putIfAbsent(serviceName, list);
            if (existing != null) {
                list = existing;
            }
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
    public void unsubscribe(String serviceName) throws Exception {
        initNamingService();

        EventListener nacosListener = nacosListeners.remove(serviceName);
        if (nacosListener != null) {
            namingService.unsubscribe(serviceName, group, nacosListener);
        }
        consumers.remove(serviceName);
    }

    /**
     * 关闭 Nacos 发现客户端，由启动壳关闭时显式调用。
     */
    @Override
    public void close() {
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

    /** 把实例变更扇出给所有业务 consumer。 */
    void dispatchInstances(String serviceName, List<ServiceInstance> instances) {
        CopyOnWriteArrayList<Consumer<List<ServiceInstance>>> callbacks = consumers.get(serviceName);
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
