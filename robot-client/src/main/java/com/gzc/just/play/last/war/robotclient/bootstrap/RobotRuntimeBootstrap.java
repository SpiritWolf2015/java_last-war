package com.gzc.just.play.last.war.robotclient.bootstrap;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.config.DeploymentMode;
import com.gzc.just.play.last.war.common.config.ServerConfig;
import com.gzc.just.play.last.war.common.config.ServerConfigXml;
import com.gzc.just.play.last.war.common.di.CommonDeserializerConfigContribution;
import com.gzc.just.play.last.war.common.di.ExplicitCollectionConfig;
import com.gzc.just.play.last.war.common.layer.process.ProcessController;
import com.gzc.just.play.last.war.common.registry.MessageHandlerRegistry;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;
import com.gzc.just.play.last.war.common.registry.ServiceRegistry;
import com.gzc.just.play.last.war.common.registry.nacos.NacosServiceDiscovery;
import com.gzc.just.play.last.war.common.registry.nacos.NacosServiceRegistry;
import com.gzc.just.play.last.war.common.scanner.MessageDeserializerScanner;
import com.gzc.just.play.last.war.common.scanner.MessageHandlerScanner;
import com.gzc.just.play.last.war.common.serializer.ExplicitDeserializerConfigCollection;
import com.gzc.just.play.last.war.robotclient.NacosServiceWatcher;
import com.gzc.just.play.last.war.robotclient.RobotClientConfig;
import com.gzc.just.play.last.war.robotclient.RobotClientManager;
import com.gzc.just.play.last.war.robotclient.RobotClientProperties;
import com.gzc.just.play.last.war.robotclient.config.RobotGraphEntryConfiguration;
import com.gzc.just.play.last.war.robotclient.config.RobotServerConfiguration;

/**
 * 机器人客户端进程级显式装配入口：把配置、进程级单例、编译期 DI 图与消息注册按确定顺序接线。
 *
 * <p>与其它服不同，robot-client 是客户端、没有 Netty 监听端口：
 * {@code RobotProcessGraphEntry} 的 2 处 init/close 由本类显式调用，
 * {@link RobotClientManager} / {@link NacosServiceWatcher} 的进程级依赖经
 * {@code configure(...)} 显式注入，SHALL NOT 依赖容器回调或字段注入。
 *
 * <p>{@code lastwar.robot.auto-connect} 控制是否真连外部服务：默认 true 时按原启动链路
 * 执行 {@code manager.initialize()}（订阅 Nacos、等待 tcpReady、启动定时任务）并创建初始机器人；
 * 可控门禁置 false 时只构建装配图、不发起任何 Nacos 订阅 / TCP 连接。
 *
 * <p><b>已知缺口（决策 11）</b>：完整 {@code robot.client.*} 配置值（初始机器人数量、
 * 登录/网关地址、默认机器人账号等）暂沿用 {@link RobotClientProperties} 默认值，
 * SHALL 另开 change 从 XML 精确注入，本轮只保证可控门禁下装配链路可达。
 * CLUSTER 形态按决策 3 显式失败。
 */
public class RobotRuntimeBootstrap implements ProcessController {

    private static final Logger LOGGER = LoggerFactory.getLogger(RobotRuntimeBootstrap.class);

    private final RobotServerConfiguration serverConfig = new RobotServerConfiguration();

    private final RobotGraphEntryConfiguration graphEntryFactory = new RobotGraphEntryConfiguration();

    private final ExplicitCollectionConfig collectionConfig = new ExplicitCollectionConfig();

    private final ServerConfigXml configXml = new ServerConfigXml();

    private final ServiceDiscovery serviceDiscovery;

    private final ServiceRegistry serviceRegistry;

    private RobotClientProperties properties;

    private NacosServiceWatcher watcher;

    private RobotClientManager manager;

    private RobotProcessGraphEntry graphEntry;

    /**
     * 构造装配入口，Nacos 客户端由 XML 配置显式构造。
     *
     * @param config 启动配置快照
     */
    public RobotRuntimeBootstrap(ServerConfig config) {
        NacosServiceDiscovery discovery = new NacosServiceDiscovery();
        discovery.configure(config);
        NacosServiceRegistry registry = new NacosServiceRegistry();
        registry.configure(config);
        this.serviceDiscovery = discovery;
        this.serviceRegistry = registry;
    }

    /**
     * 构造装配入口，由调用方显式提供客户端，供可控门禁测试使用。
     *
     * @param serviceDiscovery 服务发现客户端
     * @param serviceRegistry 服务注册客户端
     */
    RobotRuntimeBootstrap(ServiceDiscovery serviceDiscovery, ServiceRegistry serviceRegistry) {
        this.serviceDiscovery = serviceDiscovery;
        this.serviceRegistry = serviceRegistry;
    }

    /**
     * 按固定顺序完成运行时装配，并按开关决定是否真连外部服务。
     *
     * @param config 启动配置快照
     * @param mode 部署形态
     */
    public void start(ServerConfig config, DeploymentMode mode) {
        if (mode != DeploymentMode.ALL_IN_ONE) {
            throw new UnsupportedOperationException(
                "CLUSTER deployment mode (MySQL + Redis) is not implemented yet; "
                    + "it is registered as a follow-up change. Only ALL_IN_ONE is runnable.");
        }
        LOGGER.info("Starting RobotClient runtime assembly, mode={}", mode);

        boolean enabled = configXml.boolConfig(config, "robot.client.enabled", true);
        int waitTimeoutMs = configXml.intConfig(config, "robot.client.service-wait-timeout-ms", 60000);
        boolean autoConnect = configXml.boolConfig(config, "lastwar.robot.auto-connect", true);

        properties = serverConfig.robotClientProperties();
        properties.setEnabled(enabled);
        properties.setServiceWaitTimeoutMs(waitTimeoutMs);

        watcher = serverConfig.nacosServiceWatcher();
        watcher.configure(serviceDiscovery);
        manager = serverConfig.robotClientManager();

        graphEntry = graphEntryFactory.robotProcessGraphEntry(properties, watcher, manager);
        graphEntry.initializeGraph();

        MessageHandlerRegistry registry = collectionConfig.messageHandlerRegistry(
            collectionConfig.explicitHandlerCollection(List.of(graphEntry)));
        MessageHandlerScanner handlerScanner = collectionConfig.messageHandlerScanner(registry);
        handlerScanner.scanAndRegister();

        ExplicitDeserializerConfigCollection deserializerCollection =
            collectionConfig.explicitDeserializerConfigCollection(
                List.of(new CommonDeserializerConfigContribution(), graphEntry));
        MessageDeserializerScanner deserializerScanner =
            collectionConfig.messageDeserializerScanner(deserializerCollection);

        manager.configure(properties, watcher, handlerScanner, deserializerScanner);

        if (autoConnect) {
            manager.initialize();
            if (properties.getInitialCount() > 0) {
                manager.createRobots(properties.getInitialCount(), initialRobotConfig());
            }
        } else {
            LOGGER.info("Robot auto-connect disabled, skipping Nacos subscribe and robot connections");
        }

        LOGGER.info("RobotClient runtime assembly completed, enabled={}, autoConnect={}", enabled, autoConnect);
    }

    /** 按启动的逆序显式关闭全部已接线组件。 */
    public void close() {
        LOGGER.info("Stopping RobotClient runtime assembly");
        if (manager != null) {
            manager.cleanup();
        }
        if (graphEntry != null) {
            graphEntry.shutdownGraph();
        }
        if (watcher != null) {
            watcher.stop();
        }
        serviceDiscovery.close();
        serviceRegistry.close();
        LOGGER.info("RobotClient runtime assembly stopped");
    }

    /** 由配置值对象拼装初始机器人模板，完整配置值精确化登记后续 change。 */
    private RobotClientConfig initialRobotConfig() {
        RobotClientConfig template = new RobotClientConfig();
        template.setRobotId(properties.getInitialRobotId());
        template.setUsername(properties.getRobotDefault().getUsernamePrefix());
        template.setPassword(properties.getRobotDefault().getPassword());
        template.setNickname(properties.getRobotDefault().getNicknamePrefix());
        template.setSex(properties.getRobotDefault().getSex());
        template.setHeaderId(properties.getRobotDefault().getHeaderId());
        template.setPlatformId(properties.getRobotDefault().getPlatformId());
        template.setLoginServerHost(properties.getLoginServer().getHost());
        template.setLoginServerPort(properties.getLoginServer().getPort());
        template.setGateServerHost(properties.getGateServer().getHost());
        template.setGateServerPort(properties.getGateServer().getPort());
        template.setEnableAI(true);
        template.setAiType(1);
        return template;
    }

    /** 查询图入口，供装配门禁断言使用。 */
    RobotProcessGraphEntry getGraphEntry() {
        return graphEntry;
    }

    /** 查询机器人管理器，供装配门禁断言使用。 */
    RobotClientManager getRobotClientManager() {
        return manager;
    }

    /** 查询配置值对象，供装配门禁断言使用。 */
    RobotClientProperties getProperties() {
        return properties;
    }
}
