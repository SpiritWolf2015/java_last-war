package com.gzc.just.play.last.war.sceneserver.bootstrap;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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
import com.gzc.just.play.last.war.sceneserver.SceneNettyServer;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessionRegistry;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessionRuntimeFactory;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.manager.UserNetRegistry;
import com.gzc.just.play.last.war.sceneserver.config.SceneConfigManagerConfiguration;
import com.gzc.just.play.last.war.sceneserver.config.SceneConnectionManagerConfig;
import com.gzc.just.play.last.war.sceneserver.config.SceneGraphEntryConfiguration;
import com.gzc.just.play.last.war.sceneserver.config.SceneHandlerConfiguration;
import com.gzc.just.play.last.war.sceneserver.config.SceneMiscConfiguration;
import com.gzc.just.play.last.war.sceneserver.config.SceneRuntimeConfiguration;
import com.gzc.just.play.last.war.sceneserver.config.SceneServiceConfiguration;
import com.gzc.just.play.last.war.sceneserver.config.ShopConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.SsLocalCfgManager;
import com.gzc.just.play.last.war.sceneserver.connection.SceneCfgSyncService;
import com.gzc.just.play.last.war.sceneserver.connection.SceneServerConnector;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;

/**
 * 场景服进程级显式装配入口：把配置、进程级单例、编译期 DI 图与 Netty 按确定顺序接线。
 *
 * <p>复用 7 个显式工厂配置类构造 {@link ProcessGraphEntry} 的 24 个构造参数，
 * 9 处 init / close 由本类按启动顺序与逆序显式调用，SHALL NOT 依赖容器生命周期事件。
 * {@link SceneNettyServer} 经基类 {@code configure} 注入端口与角色，
 * {@link SceneServerConnector} / {@link SceneCfgSyncService} / {@link GateServerManager}
 * 经各自 {@code configure(...)} 注入配置值与 Nacos 客户端。
 *
 * <p><b>已知缺口（决策 10，骨架 + 登记缺口）</b>：去 Spring 后约 90 个类、100+ 处
 * {@code @Inject} 字段由显式工厂 {@code new} 出来的对象持有，无注入来源；
 * {@link SceneProcessConfig} 的 {@code miniBattleObjNum} 亦无注入点、保持默认 0。
 * 本轮只保证可控门禁下装配链路可达，运行期触发相关业务可能 NPE，
 * SHALL 另开 change 补构造注入与配置值精确化，SHALL NOT 静默兜底。
 * CLUSTER 形态按决策 3 显式失败。
 */
public class SceneRuntimeBootstrap implements ProcessController {

    private static final Logger LOGGER = LoggerFactory.getLogger(SceneRuntimeBootstrap.class);

    private final SceneConfigManagerConfiguration configManagerFactory = new SceneConfigManagerConfiguration();

    private final SceneRuntimeConfiguration runtimeConfig = new SceneRuntimeConfiguration();

    private final SceneMiscConfiguration miscFactory = new SceneMiscConfiguration();

    private final SceneServiceConfiguration serviceFactory = new SceneServiceConfiguration();

    private final SceneHandlerConfiguration handlerFactory = new SceneHandlerConfiguration();

    private final SceneGraphEntryConfiguration graphEntryFactory = new SceneGraphEntryConfiguration();

    private final SceneConnectionManagerConfig connectionManagerFactory = new SceneConnectionManagerConfig();

    private final ExplicitCollectionConfig collectionConfig = new ExplicitCollectionConfig();

    private final ServerConfigXml configXml = new ServerConfigXml();

    private final ServiceDiscovery serviceDiscovery;

    private final ServiceRegistry serviceRegistry;

    private SharedServerConnectionEventLoopGroup sharedEventLoopGroup;

    private ServerConnectionManager connectionManager;

    private SceneServerConnector connector;

    private SceneCfgSyncService cfgSyncService;

    private GateServerManager gateServerManager;

    private ProcessGraphEntry graphEntry;

    private SceneNettyServer nettyServer;

    /**
     * 构造装配入口，Nacos 客户端由 XML 配置显式构造。
     *
     * @param config 启动配置快照
     */
    public SceneRuntimeBootstrap(ServerConfig config) {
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
    SceneRuntimeBootstrap(ServiceDiscovery serviceDiscovery, ServiceRegistry serviceRegistry) {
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
        LOGGER.info("Starting SceneServer runtime assembly, mode={}", mode);

        int port = configXml.intConfig(config, "scene.server.port", 50001);
        String host = configXml.textConfig(config, "scene.server.host", "127.0.0.1");
        int ssid = configXml.intConfig(config, "scene.server.id", 1);
        String password = configXml.textConfig(config, "scene.server.password", "scene_password");
        boolean nacosEnabled = configXml.boolConfig(config, "spring.cloud.nacos.discovery.enabled", true);

        SceneProcessConfig processConfig = new SceneProcessConfig();
        SsLocalCfgManager ssLocalCfgManager = configManagerFactory.ssLocalCfgManager();
        ssLocalCfgManager.init();

        BattleSessionRegistry sessionRegistry = miscFactory.battleSessionRegistry();
        UserNetRegistry userNetRegistry = miscFactory.userNetRegistry();
        BattleSessionRuntimeFactory battleSessionRuntimeFactory =
            runtimeConfig.battleSessionRuntimeFactory(processConfig);
        EnhancedBattleSessionManager enhancedBattleSessionManager =
            runtimeConfig.enhancedBattleSessionManager(sessionRegistry, battleSessionRuntimeFactory, userNetRegistry);

        gateServerManager = runtimeConfig.gateServerManager();
        gateServerManager.configure(port, password);
        gateServerManager.init();

        sharedEventLoopGroup = new SharedServerConnectionEventLoopGroup();
        connectionManager = connectionManagerFactory.sceneConnectionManager(sharedEventLoopGroup);
        connector = new SceneServerConnector(connectionManager);
        connector.configure(nacosEnabled, serviceDiscovery);
        connector.init();

        nettyServer = new SceneNettyServer();
        nettyServer.configure(gateServerManager);
        cfgSyncService = new SceneCfgSyncService(connectionManager, nettyServer, ssid, host, port, password);
        cfgSyncService.init();

        ShopConfigManager shopConfigManager = configManagerFactory.shopConfigManager();
        List<SimpleMessageHandler> handlers = List.of(
            handlerFactory.askEnterBattleHandler(enhancedBattleSessionManager),
            handlerFactory.askSelectHeroHandler(),
            handlerFactory.askTrySelectHeroHandler(),
            handlerFactory.createBattleHandler(),
            handlerFactory.finishBattleResponseHandler(),
            handlerFactory.gsUserOfflineHandler(),
            handlerFactory.notifyGoodsCfgListHandler(),
            handlerFactory.notifyHeroCfgListHandler(),
            handlerFactory.notifyNpcCfgListHandler(),
            handlerFactory.notifyNewSkillCfgListHandler(),
            handlerFactory.notifyObUserHandler(),
            handlerFactory.notifyPassitiveEffectBloodSeekCfgListHandler(),
            handlerFactory.notifyPassitiveEffectReboundCfgListHandler(),
            handlerFactory.notifyPassitiveEffectReliveCfgListHandler(),
            handlerFactory.notifyPassitiveSkillCfgListHandler(),
            handlerFactory.notifyRobotAiCfgListHandler(),
            handlerFactory.notifyRobotAiPathCfgListHandler(),
            handlerFactory.notifySsGameSwitchHandler(),
            handlerFactory.notifyShopCfgListHandler(shopConfigManager),
            handlerFactory.notifySkillModelAccountCfgCfgListHandler(),
            handlerFactory.notifySkillModelBufCfgListHandler(),
            handlerFactory.notifySkillModelEmitCfgListHandler(),
            handlerFactory.notifySkillModelLeadingCfgListHandler(),
            handlerFactory.notifySkillModelLinkCfgListHandler(),
            handlerFactory.notifySkillModelMoveCfgListHandler(),
            handlerFactory.notifySkillModelPurificationCfgListHandler(),
            handlerFactory.notifySkillModelRangeCfgListHandler(),
            handlerFactory.notifySkillModelSummonCfgListHandler(),
            handlerFactory.notifySkillModelSwitchCfgListHandler(),
            handlerFactory.notifyUserNetInfoChangeHandler(),
            handlerFactory.notifyUserOfflineHandler(),
            handlerFactory.notifyUserOnlineHandler(),
            handlerFactory.reportGCMsgHandler(),
            handlerFactory.gsToSsHeartbeatHandler(),
            serviceFactory.gateServerHandler());

        graphEntry = graphEntryFactory.processGraphEntry(
            handlers, processConfig, battleSessionRuntimeFactory, runtimeConfig.navMapManager(),
            configManagerFactory.guideHurtBuildConfigManager(), configManagerFactory.mapObjConfigManager(),
            configManagerFactory.altarBornNpcConfigManager(),
            configManagerFactory.commonWildMonsterConfigManager(),
            configManagerFactory.guideBornNpcConfigManager(), runtimeConfig.robotAiConfigManager(),
            miscFactory.passiveSkillConfigManager(), configManagerFactory.skillConfigManager(),
            configManagerFactory.unitConfigManager(), enhancedBattleSessionManager,
            configManagerFactory.battleFinishProtectConfig(), configManagerFactory.mapBaseConfigManager(),
            serviceFactory.battleService(), miscFactory.battleGoodsService(),
            miscFactory.battleRecoveryAppService(), miscFactory.battleSpecialActionAppService(),
            serviceFactory.battleCombatAppService(), serviceFactory.battleEntryAppService(),
            serviceFactory.battlePhaseAppService(), gateServerManager);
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

        nettyServer.configure(config, port, host, handlerScanner, deserializerScanner, serviceRegistry);
        nettyServer.start();

        LOGGER.info("SceneServer runtime assembly completed, port={}, host={}, ssid={}", port, host, ssid);
    }

    /** 按启动的逆序显式关闭全部已接线组件。 */
    public void close() {
        LOGGER.info("Stopping SceneServer runtime assembly");
        if (nettyServer != null) {
            nettyServer.stop();
        }
        if (cfgSyncService != null) {
            cfgSyncService.destroy();
        }
        if (connector != null) {
            connector.shutdown();
        }
        if (gateServerManager != null) {
            gateServerManager.destroy();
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
        LOGGER.info("SceneServer runtime assembly stopped");
    }

    /** 查询图入口，供装配门禁断言使用。 */
    ProcessGraphEntry getGraphEntry() {
        return graphEntry;
    }

    /** 查询 Netty 服务器，供装配门禁断言使用。 */
    SceneNettyServer getSceneNettyServer() {
        return nettyServer;
    }
}
