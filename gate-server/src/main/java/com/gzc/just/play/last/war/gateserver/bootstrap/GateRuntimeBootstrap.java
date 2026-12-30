package com.gzc.just.play.last.war.gateserver.bootstrap;

import java.util.List;
import javax.inject.Inject;
import javax.inject.Singleton;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.auth.InMemoryGateTokenService;
import com.gzc.just.play.last.war.common.config.DeploymentMode;
import com.gzc.just.play.last.war.common.config.ServerConfig;
import com.gzc.just.play.last.war.common.config.ServerConfigXml;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.common.connection.SharedServerConnectionEventLoopGroup;
import com.gzc.just.play.last.war.common.di.CommonDeserializerConfigContribution;
import com.gzc.just.play.last.war.common.di.ExplicitCollectionConfig;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.layer.process.ProcessController;
import com.gzc.just.play.last.war.common.registry.MessageHandlerRegistry;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;
import com.gzc.just.play.last.war.common.registry.ServiceRegistry;
import com.gzc.just.play.last.war.common.registry.nacos.NacosServiceDiscovery;
import com.gzc.just.play.last.war.common.registry.nacos.NacosServiceRegistry;
import com.gzc.just.play.last.war.common.scanner.MessageDeserializerScanner;
import com.gzc.just.play.last.war.common.scanner.MessageHandlerScanner;
import com.gzc.just.play.last.war.common.serializer.ExplicitDeserializerConfigCollection;
import com.gzc.just.play.last.war.gateserver.GateNettyServer;
import com.gzc.just.play.last.war.gateserver.config.GateConnectionManagerConfig;
import com.gzc.just.play.last.war.gateserver.config.GateGraphEntryConfiguration;
import com.gzc.just.play.last.war.gateserver.config.GateServerConfiguration;
import com.gzc.just.play.last.war.gateserver.connection.GateServerConnector;
import com.gzc.just.play.last.war.gateserver.handler.AskPingSSHandler;
import com.gzc.just.play.last.war.gateserver.handler.CentralMessageForwarder;
import com.gzc.just.play.last.war.gateserver.handler.OrderPostToGCFromSSHandler;
import com.gzc.just.play.last.war.gateserver.handler.OrderPostToGCHandler;
import com.gzc.just.play.last.war.gateserver.handler.SceneMessageForwarder;
import com.gzc.just.play.last.war.gateserver.handler.SimpleLoginHandler;

/**
 * 网关服进程级显式装配入口：把配置、进程级单例、编译期 DI 图与网络监听按确定顺序接线。
 *
 * <p>网关服特有依赖：{@code ServerConnectionManager} 由共享事件循环组显式构造，
 * 同时供 {@code GateServerConnector}、{@code GateNettyServer} 与图入口使用；
 * {@code GateNettyServer.init()} 与 {@code GateServerConnector.init()} / {@code shutdown()}
 * 由本类按启动顺序/逆序显式调用，SHALL NOT 依赖容器生命周期事件。
 * CLUSTER 形态由 {@code DeploymentModeFactory} 构造 MySQL / Redis 实现。
 */
@Singleton
public class GateRuntimeBootstrap implements ProcessController {

    private final GateRuntimeComponent component = GateRuntimeComponent.create();

    private static final Logger LOGGER = LoggerFactory.getLogger(GateRuntimeBootstrap.class);

    private final GateServerConfiguration beanFactory = new GateServerConfiguration();

    private final GateGraphEntryConfiguration graphEntryFactory = new GateGraphEntryConfiguration();

    private final GateConnectionManagerConfig connectionManagerFactory = new GateConnectionManagerConfig();

    private final ExplicitCollectionConfig collectionConfig = new ExplicitCollectionConfig();

    private final ServerConfigXml configXml = component.serverConfigXml();

    private ServiceDiscovery serviceDiscovery;

    private ServiceRegistry serviceRegistry;

    private SharedServerConnectionEventLoopGroup sharedEventLoopGroup;

    private ServerConnectionManager connectionManager;

    private GateServerConnector gateServerConnector;

    private GateProcessGraphEntry graphEntry;

    private GateNettyServer nettyServer;

    /** 由图构造的默认实例，Nacos 客户端在启动期按配置快照注入。 */
    @Inject
    public GateRuntimeBootstrap() {
    }

    /**
     * 构造装配入口，Nacos 客户端由 XML 配置显式构造。
     *
     * @param config 启动配置快照
     */
    public GateRuntimeBootstrap(ServerConfig config) {
        configureClients(config);
    }

    /** 由图构造的实例在启动期注入 Nacos 客户端；测试构造器已提供的实例 SHALL NOT 覆盖。 */
    private void configureClients(ServerConfig config) {
        if (serviceDiscovery != null) {
            return;
        }
        NacosServiceDiscovery discovery = new NacosServiceDiscovery();
        discovery.configure(config);
        NacosServiceRegistry registry = component.nacosServiceRegistry();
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
    GateRuntimeBootstrap(ServiceDiscovery serviceDiscovery, ServiceRegistry serviceRegistry) {
        this.serviceDiscovery = serviceDiscovery;
        this.serviceRegistry = serviceRegistry;
    }

    /**
     * 按固定顺序完成运行时装配并拉起网络监听。
     *
     * @param config 启动配置快照
     * @param mode 部署形态
     */
    public void start(ServerConfig config, DeploymentMode mode) {
        configureClients(config);

        LOGGER.info("Starting GateServer runtime assembly, mode={}", mode);

        long ttlSeconds = configXml.longConfig(config, "gate.token.ttl-seconds", 60L);
        InMemoryGateTokenService gateTokenService = component.inMemoryGateTokenService();
        gateTokenService.configureTtl(ttlSeconds);
        boolean nacosEnabled = configXml.boolConfig(config, "spring.cloud.nacos.discovery.enabled", true);
        int gateServerId = configXml.intConfig(config, "gate.server.id", 1);
        String scenePassword = configXml.textConfig(config, "scene.server.password", "scene_password");

        sharedEventLoopGroup = new SharedServerConnectionEventLoopGroup();
        connectionManager = connectionManagerFactory.gateConnectionManager(sharedEventLoopGroup);

        gateServerConnector = beanFactory.gateServerConnector(connectionManager, serviceDiscovery);
        gateServerConnector.configure(nacosEnabled, serviceDiscovery, gateServerId, scenePassword);

        nettyServer = beanFactory.gateNettyServer();
        nettyServer.configure(gateTokenService, connectionManager);
        nettyServer.init();

        AskPingSSHandler askPingHandler = beanFactory.askPingSSHandler();
        CentralMessageForwarder centralForwarder = beanFactory.centralMessageForwarder(gateServerConnector);
        OrderPostToGCFromSSHandler fromSsHandler = beanFactory.orderPostToGCFromSSHandler();
        fromSsHandler.configure(nettyServer);
        OrderPostToGCHandler orderHandler = beanFactory.orderPostToGCHandler();
        orderHandler.configure(nettyServer);
        SceneMessageForwarder sceneForwarder = beanFactory.sceneMessageForwarder(gateServerConnector);
        SimpleLoginHandler loginHandler = beanFactory.simpleLoginHandler(gateServerConnector, gateTokenService);

        List<SimpleMessageHandler> handlers = List.of(
            askPingHandler, centralForwarder, fromSsHandler, orderHandler, sceneForwarder, loginHandler);
        graphEntry = graphEntryFactory.gateProcessGraphEntry(
            connectionManager, gateServerConnector, handlers);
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

        int port = configXml.intConfig(config, "gate.server.port", 40001);
        String host = configXml.serverBindHost(config, "gate.server.host");
        nettyServer.configure(config, port, host, handlerScanner, deserializerScanner, serviceRegistry);
        nettyServer.start();

        gateServerConnector.init();
        LOGGER.info("GateServer runtime assembly completed, port={}, host={}", port, host);
    }

    /** 按启动的逆序显式关闭全部已接线组件。 */
    public void close() {
        LOGGER.info("Stopping GateServer runtime assembly");
        if (nettyServer != null) {
            nettyServer.stop();
        }
        if (gateServerConnector != null) {
            gateServerConnector.shutdown();
        }
        if (graphEntry != null) {
            graphEntry.shutdownGraph();
        }
        if (connectionManager != null) {
            connectionManager.destroy();
        }
        if (sharedEventLoopGroup != null) {
            sharedEventLoopGroup.destroy();
        }
        serviceDiscovery.close();
        serviceRegistry.close();
        LOGGER.info("GateServer runtime assembly stopped");
    }

    /** 查询图入口，供装配门禁断言使用。 */
    GateProcessGraphEntry getGraphEntry() {
        return graphEntry;
    }

    /** 查询 Netty 服务器，供装配门禁断言使用。 */
    GateNettyServer getNettyServer() {
        return nettyServer;
    }
}
