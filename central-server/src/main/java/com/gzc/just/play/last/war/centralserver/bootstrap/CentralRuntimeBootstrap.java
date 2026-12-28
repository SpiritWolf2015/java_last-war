package com.gzc.just.play.last.war.centralserver.bootstrap;

import java.util.List;
import javax.inject.Inject;
import javax.inject.Singleton;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.centralserver.CentralGsNettyServer;
import com.gzc.just.play.last.war.centralserver.CentralNettyServer;
import com.gzc.just.play.last.war.centralserver.battle.BattleAchievementFacade;
import com.gzc.just.play.last.war.centralserver.battle.BattleIdGenerator;
import com.gzc.just.play.last.war.centralserver.battle.BattleManager;
import com.gzc.just.play.last.war.centralserver.battle.BattleReconciliationService;
import com.gzc.just.play.last.war.centralserver.battle.BattleRewardProperties;
import com.gzc.just.play.last.war.centralserver.battle.BattleSettlementService;
import com.gzc.just.play.last.war.centralserver.battle.GuideBattleSettlementService;
import com.gzc.just.play.last.war.centralserver.cache.CaffeineStatusCache;
import com.gzc.just.play.last.war.centralserver.cache.StatusCache;
import com.gzc.just.play.last.war.centralserver.config.AiRobotNameCfgManager;
import com.gzc.just.play.last.war.centralserver.config.CentralConnectionManagerConfig;
import com.gzc.just.play.last.war.centralserver.config.CentralGraphEntryConfiguration;
import com.gzc.just.play.last.war.centralserver.config.CentralHandlerConfiguration;
import com.gzc.just.play.last.war.centralserver.config.CentralNettyConfiguration;
import com.gzc.just.play.last.war.centralserver.config.CentralRuntimeComponent;
import com.gzc.just.play.last.war.centralserver.config.CentralServerConfig;
import com.gzc.just.play.last.war.centralserver.config.CentralServiceConfiguration;
import com.gzc.just.play.last.war.centralserver.config.MapLogicCfgManager;
import com.gzc.just.play.last.war.centralserver.config.MatchAiFillWaitConfig;
import com.gzc.just.play.last.war.centralserver.config.cs.CsCfgFanoutService;
import com.gzc.just.play.last.war.centralserver.config.cs.CsCfgManager;
import com.gzc.just.play.last.war.centralserver.config.cs.CsSkillCfgManager;
import com.gzc.just.play.last.war.centralserver.config.cs.CsUserCfgManager;
import com.gzc.just.play.last.war.centralserver.config.cs.DevUnlockCfgManager;
import com.gzc.just.play.last.war.centralserver.config.cs.GuideAwardCfgManager;
import com.gzc.just.play.last.war.centralserver.connection.CentralServerConnector;
import com.gzc.just.play.last.war.centralserver.connection.SceneServerRegistry;
import com.gzc.just.play.last.war.centralserver.global.DispatchCommandSink;
import com.gzc.just.play.last.war.centralserver.guild.GuildManager;
import com.gzc.just.play.last.war.centralserver.guild.repository.GuildMemberRepository;
import com.gzc.just.play.last.war.centralserver.guild.repository.GuildRepository;
import com.gzc.just.play.last.war.centralserver.guild.repository.JdbcGuildMemberRepository;
import com.gzc.just.play.last.war.centralserver.guild.repository.JdbcGuildRepository;
import com.gzc.just.play.last.war.centralserver.handler.AskUserGoHallHandler;
import com.gzc.just.play.last.war.centralserver.handler.CreateBattleResponseHandler;
import com.gzc.just.play.last.war.centralserver.handler.FinishBattleHandler;
import com.gzc.just.play.last.war.centralserver.handler.GsToCsHeartbeatHandler;
import com.gzc.just.play.last.war.centralserver.handler.RankingHandler;
import com.gzc.just.play.last.war.centralserver.handler.ReportGCMsgHandler;
import com.gzc.just.play.last.war.centralserver.handler.ServerStatusHandler;
import com.gzc.just.play.last.war.centralserver.handler.SsAskAllCfgListHandler;
import com.gzc.just.play.last.war.centralserver.handler.SsAskRegisteHandler;
import com.gzc.just.play.last.war.centralserver.handler.SsToCsHeartbeatHandler;
import com.gzc.just.play.last.war.centralserver.handler.SyncAllBattleInfoHandler;
import com.gzc.just.play.last.war.centralserver.handler.UpGuideBattleStepHandler;
import com.gzc.just.play.last.war.centralserver.handler.UserMessageHandler;
import com.gzc.just.play.last.war.centralserver.hero.HeroOwnershipService;
import com.gzc.just.play.last.war.centralserver.hero.JdbcUserHeroRepository;
import com.gzc.just.play.last.war.centralserver.inventory.InventoryManager;
import com.gzc.just.play.last.war.centralserver.inventory.repository.InventoryRepository;
import com.gzc.just.play.last.war.centralserver.inventory.repository.ItemRepository;
import com.gzc.just.play.last.war.centralserver.inventory.repository.ItemStackRepository;
import com.gzc.just.play.last.war.centralserver.inventory.repository.JdbcInventoryRepository;
import com.gzc.just.play.last.war.centralserver.inventory.repository.JdbcItemRepository;
import com.gzc.just.play.last.war.centralserver.inventory.repository.JdbcItemStackRepository;
import com.gzc.just.play.last.war.centralserver.match.mgr.MatchMgr;
import com.gzc.just.play.last.war.centralserver.quest.QuestBootstrap;
import com.gzc.just.play.last.war.centralserver.quest.QuestManager;
import com.gzc.just.play.last.war.centralserver.quest.repository.JdbcQuestProgressRepository;
import com.gzc.just.play.last.war.centralserver.quest.repository.JdbcQuestRepository;
import com.gzc.just.play.last.war.centralserver.quest.repository.QuestProgressRepository;
import com.gzc.just.play.last.war.centralserver.quest.repository.QuestRepository;
import com.gzc.just.play.last.war.centralserver.repository.CentralPlayerRepository;
import com.gzc.just.play.last.war.centralserver.repository.JdbcCentralPlayerRepository;
import com.gzc.just.play.last.war.centralserver.repository.JdbcStatusRepository;
import com.gzc.just.play.last.war.centralserver.service.AiRobotIdentityService;
import com.gzc.just.play.last.war.centralserver.service.AskUserGoHallService;
import com.gzc.just.play.last.war.centralserver.service.GuideBattleCreationService;
import com.gzc.just.play.last.war.centralserver.service.GuideLoginService;
import com.gzc.just.play.last.war.centralserver.service.GuideStepCompService;
import com.gzc.just.play.last.war.centralserver.service.MatchmakingService;
import com.gzc.just.play.last.war.centralserver.service.RankingService;
import com.gzc.just.play.last.war.centralserver.service.ServerStatusService;
import com.gzc.just.play.last.war.centralserver.service.UserStatusService;
import com.gzc.just.play.last.war.centralserver.service.persistence.AsyncPersistenceManager;
import com.gzc.just.play.last.war.centralserver.user.guide.GuideStepDao;
import com.gzc.just.play.last.war.common.compat.DriverManagerDataSource;
import com.gzc.just.play.last.war.common.compat.JdbcTemplate;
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

/**
 * 中心服进程级显式装配入口：把配置、进程级单例、编译期 DI 图与双端口 Netty 按确定顺序接线。
 *
 * <p>中心服持有两个 Netty 监听：主端口（SSPort，接 SceneServer）与 GS 专用端口（GSPort，
 * 接 GateServer），分别经基类 {@code configure} 注入端口与角色，SHALL NOT 共用同一端口。
 * 17 处 init / close 由本类按启动顺序与逆序显式调用，SHALL NOT 依赖容器生命周期事件。
 *
 * <p>12 个 {@code CrudRepository} 子接口均由 {@code Jdbc*Repository} 原生实现：其中 8 个由本类
 * 用 {@code jdbcTemplate(config)} 构造后注入 {@code GuildManager} / {@code InventoryManager} /
 * {@code QuestManager} / {@code QuestBootstrap}，SHALL NOT 以 null 占位装配；另 4 个
 * （{@code UserRepository} / {@code UserHeroRepository} / {@code PlayerAchievementRepository} /
 * {@code CharacterRepository}）由各自 Service 消费，其 Service 接线属独立缺口。
 * CLUSTER 形态由 {@code DeploymentModeFactory} 构造 MySQL / Redis 实现。
 */
@Singleton
public class CentralRuntimeBootstrap implements ProcessController {
    private static final Logger LOGGER = LoggerFactory.getLogger(CentralRuntimeBootstrap.class);

    private final CentralRuntimeComponent runtimeComponent = CentralRuntimeComponent.create();

    private final CentralHandlerConfiguration handlerFactory = new CentralHandlerConfiguration();

    private final CentralServiceConfiguration serviceFactory = new CentralServiceConfiguration();

    private final CentralGraphEntryConfiguration graphEntryFactory = new CentralGraphEntryConfiguration();

    private final CentralNettyConfiguration nettyFactory = new CentralNettyConfiguration();

    private final CentralConnectionManagerConfig connectionManagerFactory = new CentralConnectionManagerConfig();

    private final ExplicitCollectionConfig collectionConfig = new ExplicitCollectionConfig();

    private final ServerConfigXml configXml = runtimeComponent.serverConfigXml();

    private ServiceDiscovery serviceDiscovery;

    private ServiceRegistry serviceRegistry;

    private SharedServerConnectionEventLoopGroup sharedEventLoopGroup;

    private ServerConnectionManager connectionManager;

    private CentralServerConnector connector;

    private BattleManager battleManager;

    private AsyncPersistenceManager asyncPersistenceManager;

    private CentralProcessGraphEntry graphEntry;

    private CentralNettyServer centralNettyServer;

    private CentralGsNettyServer centralGsNettyServer;

    /** 由图构造的默认实例，Nacos 客户端在启动期按配置快照注入。 */
    @Inject
    public CentralRuntimeBootstrap() {
    }

    /**
     * 构造装配入口，Nacos 客户端由 XML 配置显式构造。
     *
     * @param config 启动配置快照
     */
    public CentralRuntimeBootstrap(ServerConfig config) {
        configureClients(config);
    }

    /** 由图构造的实例在启动期注入 Nacos 客户端；测试构造器已提供的实例 SHALL NOT 覆盖。 */
    private void configureClients(ServerConfig config) {
        if (serviceDiscovery != null) {
            return;
        }
        NacosServiceDiscovery discovery = new NacosServiceDiscovery();
        discovery.configure(config);
        NacosServiceRegistry registry = runtimeComponent.nacosServiceRegistry();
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
    CentralRuntimeBootstrap(ServiceDiscovery serviceDiscovery, ServiceRegistry serviceRegistry) {
        this.serviceDiscovery = serviceDiscovery;
        this.serviceRegistry = serviceRegistry;
    }

    /**
     * 按固定顺序完成运行时装配并拉起双端口网络监听。
     *
     * @param config 启动配置快照
     * @param mode 部署形态
     */
    public void start(ServerConfig config, DeploymentMode mode) {
        configureClients(config);

        LOGGER.info("Starting CentralServer runtime assembly, mode={}", mode);

        CentralServerConfig centralConfig = runtimeComponent.centralServerConfig();
        centralConfig.init();

        MapLogicCfgManager mapLogicCfgManager = runtimeComponent.mapLogicCfgManager();
        mapLogicCfgManager.init();
        CsCfgManager csCfgManager = runtimeComponent.csCfgManager();
        csCfgManager.init();
        CsSkillCfgManager csSkillCfgManager = runtimeComponent.csSkillCfgManager();
        csSkillCfgManager.init();
        CsUserCfgManager csUserCfgManager = runtimeComponent.csUserCfgManager();
        csUserCfgManager.init();
        AiRobotNameCfgManager aiRobotNameCfgManager = runtimeComponent.aiRobotNameCfgManager();
        aiRobotNameCfgManager.init();
        AiRobotIdentityService aiRobotIdentityService = new AiRobotIdentityService(aiRobotNameCfgManager);

        JdbcTemplate jdbcTemplate = jdbcTemplate(config);
        JdbcStatusRepository statusRepository = new JdbcStatusRepository(jdbcTemplate);
        statusRepository.init();

        QuestRepository questRepository = new JdbcQuestRepository(jdbcTemplate);
        QuestProgressRepository questProgressRepository = new JdbcQuestProgressRepository(jdbcTemplate);
        GuildRepository guildRepository = new JdbcGuildRepository(jdbcTemplate);
        GuildMemberRepository guildMemberRepository = new JdbcGuildMemberRepository(jdbcTemplate);
        CentralPlayerRepository playerRepository = new JdbcCentralPlayerRepository(jdbcTemplate);
        InventoryRepository inventoryRepository = new JdbcInventoryRepository(jdbcTemplate);
        ItemStackRepository itemStackRepository = new JdbcItemStackRepository(jdbcTemplate);
        ItemRepository itemRepository = new JdbcItemRepository(jdbcTemplate);
        StatusCache statusCache = new CaffeineStatusCache();

        asyncPersistenceManager = new AsyncPersistenceManager(statusRepository);
        asyncPersistenceManager.start();
        UserStatusService userStatusService = serviceFactory.userStatusService(
            statusRepository, statusCache, asyncPersistenceManager,
            aiRobotNameCfgManager, csUserCfgManager);
        userStatusService.init();

        RankingService rankingService = serviceFactory.rankingService();
        ServerStatusService serverStatusService = serviceFactory.serverStatusService();
        MatchmakingService matchmakingService = serviceFactory.matchmakingService();
        GuideBattleCreationService guideBattleCreationService = runtimeComponent.guideBattleCreationService();

        BattleAchievementFacade battleAchievementFacade = runtimeComponent.battleAchievementFacade();
        battleAchievementFacade.init();
        battleManager = runtimeComponent.battleManager();
        BattleIdGenerator battleIdGenerator = runtimeComponent.battleIdGenerator();
        BattleReconciliationService battleReconciliationService = runtimeComponent.battleReconciliationService();
        battleReconciliationService.configure(battleManager, battleIdGenerator);

        // 进程级业务对象显式构造（替代零调用死工厂 CentralMiscConfiguration）。
        int gateServerId = configXml.intConfig(config, "gate.server.id", 1);
        SceneServerRegistry sceneServerRegistry = runtimeComponent.sceneServerRegistry();
        MatchAiFillWaitConfig matchAiFillWaitConfig = new MatchAiFillWaitConfig(
            configXml.intConfig(config, "central.match.ai-fill-wait-seconds-min", 10),
            configXml.intConfig(config, "central.match.ai-fill-wait-seconds-max", 30));
        MatchMgr matchMgr = new MatchMgr(mapLogicCfgManager, matchAiFillWaitConfig);
        JdbcUserHeroRepository userHeroRepository = new JdbcUserHeroRepository(jdbcTemplate);
        String fallbackHeroIds = configXml.textConfig(config, "central.hero.fallback-hero-ids", "");
        HeroOwnershipService heroOwnershipService = new HeroOwnershipService(
            userHeroRepository, csUserCfgManager, csCfgManager, fallbackHeroIds);
        BattleRewardProperties battleRewardProperties = new BattleRewardProperties();

        QuestBootstrap questBootstrap = new QuestBootstrap(questRepository);
        questBootstrap.ensureDefaultBattleQuests();

        sharedEventLoopGroup = new SharedServerConnectionEventLoopGroup();
        connectionManager = connectionManagerFactory.centralConnectionManager(sharedEventLoopGroup);
        connector = new CentralServerConnector(connectionManager);
        connector.configure(configXml.boolConfig(config, "spring.cloud.nacos.discovery.enabled", true),
            serviceDiscovery);
        connector.init();

        GuildManager guildManager = new GuildManager(
            guildRepository, guildMemberRepository, playerRepository);
        InventoryManager inventoryManager = new InventoryManager(
            inventoryRepository, itemStackRepository, itemRepository);
        QuestManager questManager = new QuestManager(
            questRepository, questProgressRepository, statusRepository, statusCache);

        BattleSettlementService battleSettlementService = runtimeComponent.battleSettlementService();
        battleSettlementService.configure(userStatusService, questManager,
            battleAchievementFacade, battleRewardProperties);
        battleManager.configure(centralConfig, userStatusService, battleSettlementService,
            battleIdGenerator, sceneServerRegistry, matchMgr);

        CsCfgFanoutService fanoutService = new CsCfgFanoutService(
            csCfgManager, csSkillCfgManager, new ConfigPayloadCodec());
        CreateBattleResponseHandler createBattleHandler = handlerFactory.createBattleResponseHandler();
        FinishBattleHandler finishBattleHandler = handlerFactory.finishBattleHandler();
        RankingHandler rankingHandler = handlerFactory.rankingHandler();
        rankingHandler.configure(rankingService);
        ReportGCMsgHandler reportGcHandler = handlerFactory.reportGCMsgHandler();
        reportGcHandler.configure(userStatusService, matchmakingService);
        ServerStatusHandler statusHandler = handlerFactory.serverStatusHandler();
        statusHandler.configure(serverStatusService);
        SsAskAllCfgListHandler askCfgHandler = handlerFactory.ssAskAllCfgListHandler(fanoutService);
        SsAskRegisteHandler registeHandler = handlerFactory.ssAskRegisteHandler();
        registeHandler.configure(sceneServerRegistry, gateServerId);
        SyncAllBattleInfoHandler syncBattleHandler = handlerFactory.syncAllBattleInfoHandler();
        UserMessageHandler userHandler = handlerFactory.userMessageHandler();
        userHandler.configure(userStatusService);
        GsToCsHeartbeatHandler gsHeartbeatHandler = handlerFactory.gsToCsHeartbeatHandler();
        SsToCsHeartbeatHandler ssHeartbeatHandler = handlerFactory.ssToCsHeartbeatHandler();
        ssHeartbeatHandler.configure(sceneServerRegistry);
        UpGuideBattleStepHandler upGuideBattleStepHandler = new UpGuideBattleStepHandler();
        AskUserGoHallHandler askUserGoHallHandler = new AskUserGoHallHandler();

        List<SimpleMessageHandler> handlers = List.of(
            createBattleHandler, finishBattleHandler, rankingHandler,
            reportGcHandler, statusHandler, askCfgHandler, registeHandler,
            syncBattleHandler, userHandler, gsHeartbeatHandler, ssHeartbeatHandler,
            upGuideBattleStepHandler, askUserGoHallHandler);

        // 依赖接线：全部进程级对象构造完成后一次性注入；init() 必须在 configure 之后，
        // 且 SHALL 在全局 actor 启动之前完成匹配达成回调注册。
        matchmakingService.configure(battleManager, battleIdGenerator, userStatusService,
            mapLogicCfgManager, aiRobotIdentityService, matchMgr, connector, sceneServerRegistry,
            heroOwnershipService, gateServerId);
        matchmakingService.init();
        guideBattleCreationService.configure(battleManager, battleIdGenerator, userStatusService,
            mapLogicCfgManager, aiRobotIdentityService, sceneServerRegistry, connector,
            heroOwnershipService, gateServerId);

        DevUnlockCfgManager devUnlockCfgManager = runtimeComponent.devUnlockCfgManager();
        devUnlockCfgManager.init();
        GuideStepDao guideStepDao = runtimeComponent.guideStepDao();
        guideStepDao.configure(jdbcTemplate);
        GuideLoginService guideLoginService = runtimeComponent.guideLoginService();
        guideLoginService.configure(guideStepDao, devUnlockCfgManager, userStatusService);
        GuideStepCompService guideStepCompService = runtimeComponent.guideStepCompService();
        guideStepCompService.configure(guideStepDao);
        GuideAwardCfgManager guideAwardCfgManager = runtimeComponent.guideAwardCfgManager();
        guideAwardCfgManager.init();
        GuideBattleSettlementService guideBattleSettlementService =
            runtimeComponent.guideBattleSettlementService();
        guideBattleSettlementService.configure(guideAwardCfgManager, guideStepDao,
            userStatusService, userHeroRepository, connector, devUnlockCfgManager);
        battleSettlementService.configureGuideSettlement(guideBattleSettlementService);
        AskUserGoHallService askUserGoHallService = runtimeComponent.askUserGoHallService();
        askUserGoHallService.configure(userStatusService, connector);

        graphEntry = graphEntryFactory.centralProcessGraphEntry(centralConfig, connectionManager,
            matchmakingService, battleManager, guildManager, inventoryManager, questManager, handlers);
        graphEntry.initializeGraph();

        // 依赖接线：图初始化后取出命令通道，显式注入给 battle handler 与入站消息 handler；
        // SHALL NOT 用容器反查 / getInstance() / 反射字段注入。
        DispatchCommandSink commandSink = graphEntry.getActorCommandSink();
        // 连接状态 owner 的回调结果动作经同一命令通道回投 central 全局 actor（design D6.4）
        matchmakingService.configureCommandSink(commandSink);
        guideBattleCreationService.configureCommandSink(commandSink);
        rankingHandler.configureCommandSink(commandSink);
        userHandler.configureCommandSink(commandSink);
        registeHandler.configureCommandSink(commandSink);
        ssHeartbeatHandler.configureCommandSink(commandSink);
        createBattleHandler.configure(battleManager, commandSink);
        finishBattleHandler.configure(battleManager, commandSink);
        syncBattleHandler.configure(battleReconciliationService, commandSink);
        reportGcHandler.configureGuideBattle(guideBattleCreationService, commandSink);
        reportGcHandler.configureGuideLogin(guideLoginService);
        reportGcHandler.configureGuideStepComp(guideStepCompService);
        upGuideBattleStepHandler.configure(guideStepDao, commandSink);
        askUserGoHallHandler.configure(askUserGoHallService, commandSink);
        MessageHandlerRegistry registry = collectionConfig.messageHandlerRegistry(
            collectionConfig.explicitHandlerCollection(List.of(graphEntry)));
        MessageHandlerScanner handlerScanner = collectionConfig.messageHandlerScanner(registry);
        handlerScanner.scanAndRegister();

        ExplicitDeserializerConfigCollection deserializerCollection =
            collectionConfig.explicitDeserializerConfigCollection(
                List.of(new CommonDeserializerConfigContribution(), graphEntry));
        MessageDeserializerScanner deserializerScanner =
            collectionConfig.messageDeserializerScanner(deserializerCollection);

        String host = configXml.serverBindHost(config, "central.server.host");
        int mainPort = configXml.intConfig(config, "central.server.port", 60001);
        int gsPort = configXml.intConfig(config, "central.server.gs-port", 60002);
        centralNettyServer = nettyFactory.centralNettyServer();
        centralNettyServer.configure(config, mainPort, host, handlerScanner, deserializerScanner, serviceRegistry);
        centralNettyServer.start();
        centralGsNettyServer = nettyFactory.centralGsNettyServer();
        centralGsNettyServer.configure(config, gsPort, host, handlerScanner, deserializerScanner, serviceRegistry);
        centralGsNettyServer.start();

        LOGGER.info("CentralServer runtime assembly completed, mainPort={}, gsPort={}, host={}",
            mainPort, gsPort, host);
    }

    /** 按启动的逆序显式关闭全部已接线组件。 */
    public void close() {
        LOGGER.info("Stopping CentralServer runtime assembly");
        if (centralGsNettyServer != null) {
            centralGsNettyServer.stop();
        }
        if (centralNettyServer != null) {
            centralNettyServer.stop();
        }
        if (graphEntry != null) {
            graphEntry.shutdownGraph();
        }
        if (connector != null) {
            connector.shutdown();
        }
        if (asyncPersistenceManager != null) {
            asyncPersistenceManager.stop();
        }
        if (battleManager != null) {
            battleManager.destroy();
        }
        if (connectionManager != null) {
            connectionManager.destroy();
        }
        if (sharedEventLoopGroup != null) {
            sharedEventLoopGroup.destroy();
        }
        serviceDiscovery.close();
        serviceRegistry.close();
        LOGGER.info("CentralServer runtime assembly stopped");
    }

    /** 由 XML 的 sqlite 路径构造轻量 JDBC 模板，测试可用 :memory: 避免文件副作用。 */
    private JdbcTemplate jdbcTemplate(ServerConfig config) {
        String path = configXml.textConfig(config, "sqlite.database.path", "./data/dev.db");
        DriverManagerDataSource dataSource = new DriverManagerDataSource();
        dataSource.setDriverClassName("org.sqlite.JDBC");
        dataSource.setUrl("jdbc:sqlite:" + path);
        return new JdbcTemplate(dataSource);
    }

    /** 查询图入口，供装配门禁断言使用。 */
    CentralProcessGraphEntry getGraphEntry() {
        return graphEntry;
    }

    /** 查询主端口 Netty 服务器，供装配门禁断言使用。 */
    CentralNettyServer getCentralNettyServer() {
        return centralNettyServer;
    }

    /** 查询 GS 专用端口 Netty 服务器，供装配门禁断言使用。 */
    CentralGsNettyServer getCentralGsNettyServer() {
        return centralGsNettyServer;
    }
}
