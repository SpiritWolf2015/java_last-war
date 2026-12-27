package com.gzc.just.play.last.war.common.registry.nacos;

import java.util.Properties;
import javax.inject.Inject;
import javax.inject.Singleton;

import com.alibaba.nacos.api.exception.NacosException;
import com.alibaba.nacos.api.naming.NamingFactory;
import com.alibaba.nacos.api.naming.NamingService;
import com.alibaba.nacos.api.naming.pojo.Instance;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.config.ServerConfig;
import com.gzc.just.play.last.war.common.config.ServerConfigXml;
import com.gzc.just.play.last.war.common.config.StartupComponent;
import com.gzc.just.play.last.war.common.distributed.ServiceInstance;
import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.common.registry.ServiceRegistry;

/**
 * Nacos服务注册实现
 */
@Singleton
public class NacosServiceRegistry implements ServiceRegistry, ProcessDao {

    /** 由图构造的默认实例。 */
    @Inject
    public NacosServiceRegistry() {
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(NacosServiceRegistry.class);

    private NamingService namingService;

    private String serverAddr;

    private String namespace;

    private String group;

    private boolean enabled;

    /**
     * 显式注入 Nacos 连接配置，替代容器对字段的隐式注入。
     *
     * @param config 启动配置快照
     */
    public void configure(ServerConfig config) {
        ServerConfigXml xml = StartupComponent.create().serverConfigXml();
        this.serverAddr = xml.nacosServerAddr(config);
        this.namespace = xml.textConfig(config, "spring.cloud.nacos.discovery.namespace", "");
        this.group = xml.textConfig(config, "spring.cloud.nacos.discovery.group", "DEFAULT_GROUP");
        this.enabled = xml.boolConfig(config, "spring.cloud.nacos.discovery.enabled", true);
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
            LOGGER.info("Nacos naming service initialized: serverAddr={}, namespace={}", serverAddr, namespace);
        }
    }

    @Override
    public void register(ServiceInstance instance) throws Exception {
        initNamingService();

        Instance nacosInstance = convertToNacosInstance(instance);
        String serviceName = instance.getServiceName();

        namingService.registerInstance(serviceName, group, nacosInstance);
        LOGGER.info("Registered service instance: serviceName={}, instanceId={}, host={}, port={}",
            serviceName, instance.getInstanceId(), instance.getHost(), instance.getPort());
    }

    @Override
    public void deregister(ServiceInstance instance) throws Exception {
        initNamingService();

        String serviceName = instance.getServiceName();
        namingService.deregisterInstance(serviceName, group, instance.getHost(), instance.getPort());
        LOGGER.info("Deregistered service instance: serviceName={}, host={}, port={}",
            serviceName, instance.getHost(), instance.getPort());
    }

    @Override
    public void update(ServiceInstance instance) throws Exception {
        // Nacos通过重新注册来更新实例信息
        register(instance);
    }

    @Override
    public void setStatus(ServiceInstance instance, boolean healthy) throws Exception {
        initNamingService();

        // Nacos通过更新实例健康状态
        Instance nacosInstance = convertToNacosInstance(instance);
        nacosInstance.setHealthy(healthy);

        String serviceName = instance.getServiceName();
        namingService.registerInstance(serviceName, group, nacosInstance);
        LOGGER.info("Updated service instance status: serviceName={}, instanceId={}, healthy={}",
            serviceName, instance.getInstanceId(), healthy);
    }

    /**
     * 关闭 Nacos 命名服务，由启动壳关闭时显式调用。
     */
    @Override
    public void close() {
        if (namingService != null) {
            try {
                namingService.shutDown();
                LOGGER.info("Nacos naming service closed");
            } catch (Exception e) {
                LOGGER.error("Error closing Nacos naming service", e);
            }
        }
    }

    /**
     * 将ServiceInstance转换为Nacos Instance
     */
    private Instance convertToNacosInstance(ServiceInstance instance) {
        Instance nacosInstance = new Instance();
        nacosInstance.setInstanceId(instance.getInstanceId());
        nacosInstance.setIp(instance.getHost());
        nacosInstance.setPort(instance.getPort());
        nacosInstance.setHealthy(true);
        nacosInstance.setEnabled(true);
        nacosInstance.setWeight(1.0);
        nacosInstance.setMetadata(instance.getMetadata());
        return nacosInstance;
    }
}
