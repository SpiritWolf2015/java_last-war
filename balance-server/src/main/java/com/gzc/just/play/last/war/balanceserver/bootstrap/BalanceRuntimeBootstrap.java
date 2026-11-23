package com.gzc.just.play.last.war.balanceserver.bootstrap;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.balanceserver.BalanceNettyServer;
import com.gzc.just.play.last.war.balanceserver.config.BalanceGraphEntryConfiguration;
import com.gzc.just.play.last.war.balanceserver.config.BalanceServerConfiguration;
import com.gzc.just.play.last.war.balanceserver.handler.BalanceLoginHandler;
import com.gzc.just.play.last.war.balanceserver.handler.HealthCheckHandler;
import com.gzc.just.play.last.war.balanceserver.handler.LoadBalanceHandler;
import com.gzc.just.play.last.war.balanceserver.handler.ServerListHandler;
import com.gzc.just.play.last.war.balanceserver.handler.ServerStatusHandler;
import com.gzc.just.play.last.war.balanceserver.manager.ServerManager;
import com.gzc.just.play.last.war.common.auth.GateTokenService;
import com.gzc.just.play.last.war.common.auth.InMemoryGateTokenService;
import com.gzc.just.play.last.war.common.config.DeploymentMode;
import com.gzc.just.play.last.war.common.config.ServerConfig;
import com.gzc.just.play.last.war.common.config.ServerConfigXml;
import com.gzc.just.play.last.war.common.di.CommonDeserializerConfigContribution;
import com.gzc.just.play.last.war.common.di.ExplicitCollectionConfig;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.layer.process.ProcessController;
import com.gzc.just.play.last.war.common.registry.ExplicitHandlerCollection;
import com.gzc.just.play.last.war.common.registry.MessageHandlerRegistry;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;
import com.gzc.just.play.last.war.common.registry.ServiceRegistry;
import com.gzc.just.play.last.war.common.registry.nacos.NacosServiceDiscovery;
import com.gzc.just.play.last.war.common.registry.nacos.NacosServiceRegistry;
import com.gzc.just.play.last.war.common.scanner.MessageDeserializerScanner;
import com.gzc.just.play.last.war.common.scanner.MessageHandlerScanner;
import com.gzc.just.play.last.war.common.serializer.ExplicitDeserializerConfigCollection;

/**
 * 平衡服进程级显式装配入口：把配置、进程级单例、编译期 DI 图与网络监听按确定顺序接线。
 *
 * <p>平衡服特有循环：handler 依赖图里的 {@code ServerManager}，而图入口构造需要 handler 集合。
 * 装配顺序 SHALL 为「先构建图并取回 ServerManager → 再构造 handler → 显式集合注册」，
 * 原 Spring 的 {@code @Lazy} 绕行不再需要。所有 init / close 由本类显式调用，
 * SHALL NOT 依赖容器生命周期事件。CLUSTER 形态按决策 3 显式失败。
 */
public class BalanceRuntimeBootstrap implements ProcessController {

    private static final Logger LOGGER = LoggerFactory.getLogger(BalanceRuntimeBootstrap.class);

    private final BalanceServerConfiguration beanFactory = new BalanceServerConfiguration();

    private final BalanceGraphEntryConfiguration graphEntryFactory = new BalanceGraphEntryConfiguration();

    private final ExplicitCollectionConfig collectionConfig = new ExplicitCollectionConfig();

    private final ServerConfigXml configXml = new ServerConfigXml();

    private final ServiceDiscovery serviceDiscovery;

    private final ServiceRegistry serviceRegistry;

    private BalanceProcessGraphEntry graphEntry;

    private BalanceNettyServer nettyServer;

    private BalanceLoginHandler balanceLoginHandler;

    /**
     * 构造装配入口，Nacos 客户端由 XML 配置显式构造。
     *
     * @param config 启动配置快照
     */
    public BalanceRuntimeBootstrap(ServerConfig config) {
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
    BalanceRuntimeBootstrap(ServiceDiscovery serviceDiscovery, ServiceRegistry serviceRegistry) {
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
        if (mode != DeploymentMode.ALL_IN_ONE) {
            throw new UnsupportedOperationException(
                "CLUSTER deployment mode (MySQL + Redis) is not implemented yet; "
                    + "it is registered as a follow-up change. Only ALL_IN_ONE is runnable.");
        }
        LOGGER.info("Starting BalanceServer runtime assembly, mode={}", mode);

        long ttlSeconds = configXml.longConfig(config, "gate.token.ttl-seconds", 60L);
        long waitTimeoutMs = configXml.longConfig(config, "lastwar.nacos.wait-timeout-ms", 60000L);
        GateTokenService gateTokenService = new InMemoryGateTokenService(ttlSeconds);

        graphEntry = graphEntryFactory.balanceProcessGraphEntry(serviceDiscovery, List.of());
        graphEntry.initializeGraph();
        ServerManager serverManager = beanFactory.serverManager(graphEntry);

        HealthCheckHandler healthHandler = beanFactory.healthCheckHandler(serverManager);
        LoadBalanceHandler loadHandler = beanFactory.loadBalanceHandler(serverManager);
        ServerListHandler listHandler = beanFactory.serverListHandler(serverManager);
        ServerStatusHandler statusHandler = beanFactory.serverStatusHandler(serverManager);
        balanceLoginHandler = beanFactory.balanceLoginHandler(
            gateTokenService, serviceDiscovery, ttlSeconds, waitTimeoutMs);

        List<SimpleMessageHandler> handlers = List.of(
            healthHandler, loadHandler, listHandler, statusHandler, balanceLoginHandler);
        ExplicitHandlerCollection collection = new ExplicitHandlerCollection(handlers);
        MessageHandlerRegistry registry = collectionConfig.messageHandlerRegistry(collection);
        MessageHandlerScanner handlerScanner = collectionConfig.messageHandlerScanner(registry);
        handlerScanner.scanAndRegister();

        ExplicitDeserializerConfigCollection deserializerCollection =
            collectionConfig.explicitDeserializerConfigCollection(
                List.of(new CommonDeserializerConfigContribution(), graphEntry));
        MessageDeserializerScanner deserializerScanner =
            collectionConfig.messageDeserializerScanner(deserializerCollection);

        int port = configXml.intConfig(config, "balance.server.port", 7001);
        String host = configXml.textConfig(config, "balance.server.host", "127.0.0.1");
        nettyServer = beanFactory.balanceNettyServer();
        nettyServer.configure(config, port, host, handlerScanner, deserializerScanner, serviceRegistry);
        nettyServer.start();
        LOGGER.info("BalanceServer runtime assembly completed, port={}, host={}", port, host);
    }

    /** 按启动的逆序显式关闭全部已接线组件。 */
    public void close() {
        LOGGER.info("Stopping BalanceServer runtime assembly");
        if (nettyServer != null) {
            nettyServer.stop();
        }
        if (graphEntry != null) {
            graphEntry.shutdownGraph();
        }
        if (balanceLoginHandler != null) {
            balanceLoginHandler.shutdownGateAddrExecutor();
        }
        serviceDiscovery.close();
        serviceRegistry.close();
        LOGGER.info("BalanceServer runtime assembly stopped");
    }

    /** 查询图入口，供装配门禁断言使用。 */
    BalanceProcessGraphEntry getGraphEntry() {
        return graphEntry;
    }

    /** 查询 Netty 服务器，供装配门禁断言使用。 */
    BalanceNettyServer getNettyServer() {
        return nettyServer;
    }
}
