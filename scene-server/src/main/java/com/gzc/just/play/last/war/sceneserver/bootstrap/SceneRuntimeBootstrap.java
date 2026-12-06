package com.gzc.just.play.last.war.sceneserver.bootstrap;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.config.DeploymentMode;
import com.gzc.just.play.last.war.common.config.ServerConfig;
import com.gzc.just.play.last.war.common.config.ServerConfigXml;
import com.gzc.just.play.last.war.common.config.cs.ConfigPayloadCodec;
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
import com.gzc.just.play.last.war.sceneserver.config.SceneFunctionSwitchManager;
import com.gzc.just.play.last.war.sceneserver.config.SceneGraphEntryConfiguration;
import com.gzc.just.play.last.war.sceneserver.config.SceneHandlerConfiguration;
import com.gzc.just.play.last.war.sceneserver.config.SceneMiscConfiguration;
import com.gzc.just.play.last.war.sceneserver.config.SceneRuntimeConfiguration;
import com.gzc.just.play.last.war.sceneserver.config.SceneServiceConfiguration;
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
 * <p>构造注入已收口：45 个进程级对象由 6 个 {@code Scene*Configuration}
 * 显式工厂按依赖传参构造，字段上 SHALL NOT 残留 {@code @Inject}；无参构造仅供历史测试
 * 反射注入使用。{@link SceneProcessConfig} 的 {@code miniBattleObjNum} 由本类从
 * {@code ServerConfig.xml} 的 {@code lastwar.battle.mini-battle-obj-num} 精确注入。
 * 另 35 处构造器 {@code @Inject} 属于 Dagger 图管理的战斗级对象，保持不变。
 * CLUSTER 形态由 {@code DeploymentModeFactory} 构造 MySQL / Redis 实现。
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
        LOGGER.info("Starting SceneServer runtime assembly, mode={}", mode);

        int port = configXml.intConfig(config, "scene.server.port", 50001);
        String host = configXml.textConfig(config, "scene.server.host", "127.0.0.1");
        int ssid = configXml.intConfig(config, "scene.server.id", 1);
        String password = configXml.textConfig(config, "scene.server.password", "scene_password");
        boolean nacosEnabled = configXml.boolConfig(config, "spring.cloud.nacos.discovery.enabled", true);

        long miniBattleObjNum = configXml.longConfig(config, "lastwar.battle.mini-battle-obj-num", 112L);
        SceneProcessConfig processConfig = new SceneProcessConfig(miniBattleObjNum);
        SsLocalCfgManager ssLocalCfgManager = configManagerFactory.ssLocalCfgManager();
        ssLocalCfgManager.init();

        BattleSessionRegistry sessionRegistry = miscFactory.battleSessionRegistry();
        UserNetRegistry userNetRegistry = miscFactory.userNetRegistry();
        BattleSessionRuntimeFactory battleSessionRuntimeFactory =
            runtimeConfig.battleSessionRuntimeFactory(processConfig);
        gateServerManager = runtimeConfig.gateServerManager();
        EnhancedBattleSessionManager enhancedBattleSessionManager =
            runtimeConfig.enhancedBattleSessionManager(sessionRegistry, battleSessionRuntimeFactory, userNetRegistry,
                gateServerManager);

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

        // 进程级依赖按拓扑顺序一次性构造；handlers 与图入口 SHALL 复用同一实例。
        var functionSwitch = new SceneFunctionSwitchManager();
        var configPayloadCodec = new ConfigPayloadCodec();
        var shopConfigManager = configManagerFactory.shopConfigManager(configPayloadCodec);
        var skillConfigManager = configManagerFactory.skillConfigManager(configPayloadCodec);
        var unitConfigManager = configManagerFactory.unitConfigManager(configPayloadCodec);
        var robotAiConfigManager = runtimeConfig.robotAiConfigManager(configPayloadCodec);
        var passiveSkillConfigManager = miscFactory.passiveSkillConfigManager(configPayloadCodec);
        var battlePhaseDurations = configManagerFactory.battlePhaseDurationConfig();
        var heroBirthConfig = configManagerFactory.heroBirthConfigManager();
        var hatePolicy = miscFactory.defaultHatePolicy();
        var targetSelectionService = runtimeConfig.targetSelectionService(hatePolicy);
        var battleReconnectAssembler = miscFactory.battleReconnectAssembler();
        var battleMessageParser = runtimeConfig.battleMessageParser(enhancedBattleSessionManager);
        var battleHeroTypeAssigner = runtimeConfig.battleHeroTypeAssigner(
            unitConfigManager, configManagerFactory.userHeroConfigManager());
        var battleService = serviceFactory.battleService(
            battlePhaseDurations, heroBirthConfig, enhancedBattleSessionManager, gateServerManager,
            battleHeroTypeAssigner, unitConfigManager);
        var battleCommandExecutor = serviceFactory.battleCommandExecutor(
            battleService, enhancedBattleSessionManager);
        var battleMessageService = serviceFactory.battleMessageService(
            enhancedBattleSessionManager, gateServerManager, battlePhaseDurations, connectionManager);
        var battleMessageRoutingService = serviceFactory.battleMessageRoutingService(
            battleMessageParser, battleMessageService);
        var battleCombatAppService = serviceFactory.battleCombatAppService(
            battleService, battleCommandExecutor, targetSelectionService);
        var battleEntryAppService = serviceFactory.battleEntryAppService(
            battleService, battlePhaseDurations, enhancedBattleSessionManager, battleReconnectAssembler);
        var battlePhaseAppService = serviceFactory.battlePhaseAppService(
            battleService, battleCommandExecutor);
        var battleGoodsService = miscFactory.battleGoodsService(battleCommandExecutor);
        var battleRecoveryAppService = miscFactory.battleRecoveryAppService(battleCommandExecutor);
        var battleSpecialActionAppService = miscFactory.battleSpecialActionAppService(battleCommandExecutor);
        var gateServerHandler = serviceFactory.gateServerHandler(gateServerManager);
        List<SimpleMessageHandler> handlers = List.of(
            handlerFactory.askEnterBattleHandler(enhancedBattleSessionManager),
            handlerFactory.askSelectHeroHandler(enhancedBattleSessionManager),
            handlerFactory.askTrySelectHeroHandler(enhancedBattleSessionManager),
            handlerFactory.createBattleHandler(battleMessageRoutingService),
            handlerFactory.finishBattleResponseHandler(),
            handlerFactory.gsUserOfflineHandler(enhancedBattleSessionManager, gateServerManager),
            handlerFactory.notifyGoodsCfgListHandler(unitConfigManager, skillConfigManager),
            handlerFactory.notifyHeroCfgListHandler(unitConfigManager, skillConfigManager),
            handlerFactory.notifyNpcCfgListHandler(unitConfigManager, skillConfigManager),
            handlerFactory.notifyNewSkillCfgListHandler(skillConfigManager),
            handlerFactory.notifyObUserHandler(enhancedBattleSessionManager),
            handlerFactory.notifyPassitiveEffectBloodSeekCfgListHandler(
                skillConfigManager, passiveSkillConfigManager),
            handlerFactory.notifyPassitiveEffectReboundCfgListHandler(skillConfigManager, passiveSkillConfigManager),
            handlerFactory.notifyPassitiveEffectReliveCfgListHandler(skillConfigManager, passiveSkillConfigManager),
            handlerFactory.notifyPassitiveSkillCfgListHandler(skillConfigManager, passiveSkillConfigManager),
            handlerFactory.notifyRobotAiCfgListHandler(skillConfigManager, robotAiConfigManager),
            handlerFactory.notifyRobotAiPathCfgListHandler(skillConfigManager, robotAiConfigManager),
            handlerFactory.notifySsGameSwitchHandler(functionSwitch),
            handlerFactory.notifyShopCfgListHandler(shopConfigManager),
            handlerFactory.notifySkillModelAccountCfgCfgListHandler(skillConfigManager),
            handlerFactory.notifySkillModelBufCfgListHandler(skillConfigManager),
            handlerFactory.notifySkillModelEmitCfgListHandler(skillConfigManager),
            handlerFactory.notifySkillModelLeadingCfgListHandler(skillConfigManager),
            handlerFactory.notifySkillModelLinkCfgListHandler(skillConfigManager),
            handlerFactory.notifySkillModelMoveCfgListHandler(skillConfigManager),
            handlerFactory.notifySkillModelPurificationCfgListHandler(skillConfigManager),
            handlerFactory.notifySkillModelRangeCfgListHandler(skillConfigManager),
            handlerFactory.notifySkillModelSummonCfgListHandler(skillConfigManager),
            handlerFactory.notifySkillModelSwitchCfgListHandler(skillConfigManager),
            handlerFactory.notifyUserNetInfoChangeHandler(enhancedBattleSessionManager),
            handlerFactory.notifyUserOfflineHandler(enhancedBattleSessionManager),
            handlerFactory.notifyUserOnlineHandler(enhancedBattleSessionManager),
            handlerFactory.reportGCMsgHandler(enhancedBattleSessionManager, gateServerManager),
            handlerFactory.gsToSsHeartbeatHandler(),
            gateServerHandler);

        graphEntry = graphEntryFactory.processGraphEntry(
            handlers, processConfig, battleSessionRuntimeFactory, runtimeConfig.navMapManager(),
            configManagerFactory.guideHurtBuildConfigManager(), configManagerFactory.mapObjConfigManager(),
            configManagerFactory.altarBornNpcConfigManager(),
            configManagerFactory.commonWildMonsterConfigManager(),
            configManagerFactory.guideBornNpcConfigManager(), robotAiConfigManager,
            passiveSkillConfigManager, skillConfigManager,
            unitConfigManager, enhancedBattleSessionManager,
            configManagerFactory.battleFinishProtectConfig(), configManagerFactory.mapBaseConfigManager(),
            battleService, battleGoodsService,
            battleRecoveryAppService, battleSpecialActionAppService,
            battleCombatAppService, battleEntryAppService,
            battlePhaseAppService, gateServerManager, functionSwitch);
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

        // 配置握手必须在 handler 注册表就绪后发起：CS 收到 AskAllCfgList 会立即回推
        // 22 条配置，若早于 nettyServer.start() 则 owns() 查不到归属而全部丢弃。
        cfgSyncService.init();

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
