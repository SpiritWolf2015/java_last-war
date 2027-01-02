package com.gzc.just.play.last.war.sceneserver.battle.di;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.ai.factory.BattleAiFactory;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSkillMemory;
import com.gzc.just.play.last.war.sceneserver.battle.effect.BattleEffectChainFacade;
import com.gzc.just.play.last.war.sceneserver.battle.effect.BattleEffectChainService;
import com.gzc.just.play.last.war.sceneserver.battle.effect.BattleEffectManager;
import com.gzc.just.play.last.war.sceneserver.battle.finish.BattleFinishRulesService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleActorRuntime;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleLifecycleCoordinator;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleLifecycleState;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleMapNpcManager;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattlePhaseHeartbeatDelegate;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleRuntimeContext;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSpecializedLifecycle;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleThreadContext;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleTickDispatcher;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleRuntimeState;
import com.gzc.just.play.last.war.sceneserver.battle.space.BattleSpaceService;
import com.gzc.just.play.last.war.sceneserver.battle.system.ActionStateSyncSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleEffectTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleGoodsRuleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleGuideEventService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleHeartbeatTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleHeroAiQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleHeroAssistService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleHurtRuleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMovementAppService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleNotifyService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattlePassiveTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleReconnectSnapshotService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleRecoveryAppService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleRobotAiTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSightRegistrationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSightTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSpawnSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitAccessFallbackService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitEventBridgeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.system.MovementSyncSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.RobotAiSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillStateSyncSystem;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCommandAccessImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleDataSource;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccessImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleGuideAccessImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleLifecycleAccessImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleLookupGatewayImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMessageGatewayHandle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMessageGatewayImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGatewayHandle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGatewayImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePartialCapabilityGatewayImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerIntentLookupImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerMembershipService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerRuntimeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleRuntimeStateDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitCapabilityGatewayImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookupImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleWorldLifecycleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BuffManagerFactory;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitTable;
import com.gzc.just.play.last.war.sceneserver.config.AltarBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.CommonWildMonsterConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideHurtBuildConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapBaseConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapObjConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.SceneFunctionSwitchManager;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.effect.factory.BattleEffectFactory;
import com.gzc.just.play.last.war.sceneserver.gameobject.factory.BattleUnitFactory;
import com.gzc.just.play.last.war.sceneserver.move.astar.NavMapManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillManager;
import com.gzc.just.play.last.war.sceneserver.process.BattleUnitBehaviorService;
import com.gzc.just.play.last.war.sceneserver.process.BattleUnitCombatService;
import com.gzc.just.play.last.war.sceneserver.process.BattleUnitMovementService;
import com.gzc.just.play.last.war.sceneserver.process.DamageService;
import com.gzc.just.play.last.war.sceneserver.process.PassiveSkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.process.PlayerRegistry;
import com.gzc.just.play.last.war.sceneserver.process.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.process.SightNotifyService;
import com.gzc.just.play.last.war.sceneserver.process.UnitCapabilityProviderAccess;
import com.gzc.just.play.last.war.sceneserver.skill.factory.BattleSkillFactory;

/**
 * 战斗图的初始化阶段：由图构造本场全部承载者并集中承接双向延迟解析。
 *
 * <p>单轨化批 4：原 {@code BattleAssembler} 的构造职责迁入本类，
 * 45 个战斗级对象由 {@code @Inject} 构造器注入（编译期图提供），
 * 运行期仍需构造的承载者与 {@code bindXxx} 集中在 {@link #initialize}。
 * 本类 SHALL NOT 注入 {@link BattleSession}：{@code provideBattleSession}
 * 会调用初始化阶段，注入根对象即形成编译期环。
 *
 */
@BattleScope
public class BattleGraphInitializer {

    public BattlePlayerRuntimeService playerRuntimeService;
    public BattleConfigLookup configLookup;
    public SkillConfigManager skillConfig;
    public UnitConfigManager unitConfig;
    public RobotAiConfigManager robotAiConfig;
    public PassiveSkillConfigManager passiveSkillConfig;
    public GuideHurtBuildConfigManager guideHurtBuildConfig;
    public MapObjConfigManager mapObjConfig;
    public AltarBornNpcConfigManager altarBornNpcConfig;
    public CommonWildMonsterConfigManager commonWildMonsterConfig;
    public GuideBornNpcConfigManager guideBornNpcConfig;
    public MapBaseConfigManager mapBaseConfig;

    public BattleEffectFactory effectFactory;
    private final DamageService damageService;
    public BattleSkillFactory skillFactory;
    public BattleAiFactory aiFactory;
    public BattleUnitFactory unitFactory;
    public UnitRegistry unitRegistry;
    /** 运行态共享容器：根对象与 L0 承载者持有同一实例。 */
    public BattleRuntimeState runtimeState;
    public BattleRuntimeStateDao stateDao;

    public BattleRuntimeContext runtimeContext;
    public RobotSkillMemory robotSkillMemory;
    public BattleMessageGatewayImpl messageGateway;
    public BattleNotifyGatewayImpl notifyGateway;
    public BattleUnitCombatService combatService;
    public BattleUnitMovementService movementService;
    public BattleUnitBehaviorService behaviorService;
    public BattleUnitCapabilityGatewayImpl unitCapabilityGateway;
    public BattleLookupGatewayImpl lookupGateway;
    public BattlePartialCapabilityGatewayImpl partialGateway;
    public BattleEffectChainAccessImpl effectChainAccess;
    public BattleUnitSpaceLookupImpl unitSpaceLookup;
    public BattleGuideAccessImpl guideAccess;
    public BattleLifecycleAccessImpl lifecycleAccess;
    public BattleRecoveryAppService battleRecoveryAppService;
    public BattleSpecializedLifecycle specializedLifecycle;
    public BattlePlayerIntentLookupImpl playerIntentLookup;
    public BattleNotifyGatewayHandle notifyHandle;
    public BattleMessageGatewayHandle messageHandle;
    public BattleCommandAccessImpl commandAccess;
    public BattleCapabilityBundle bundle;
    public UnitCapabilityProviderAccess capabilityProvider;
    public BattleThreadContext threadContext;
    public BattleLifecycleState lifecycleState;

    public BattleEffectManager effectManager;
    public PassiveSkillManager passiveSkillManager;
    public RobotAiSystem robotAiSystem;
    public SightSystem sightSystem;
    public BattlePlayerMembershipService playerMembershipService;
    public ActionStateSyncSystem actionStateSyncSystem;
    public BattlePassiveTickSystem passiveTickSystem;
    public SkillStateSyncSystem skillStateSyncSystem;
    public MovementSyncSystem movementSyncSystem;
    public BattleSpawnSystem spawnSystem;
    public BattleSpaceService spaceService;
    public BattleGoodsRuleService goodsRuleService;
    public BattleWorldLifecycleService worldLifecycleService;
    public BattleUnitTickSystem unitTickSystem;
    public BattleEffectTickSystem effectTickSystem;
    public BattleSightTickSystem sightTickSystem;
    public BattleRobotAiTickSystem robotAiTickSystem;
    public BattleNotifyService notifyService;
    public BattleReconnectSnapshotService reconnectSnapshotService;
    public BattleHeroAiQueryService heroAiQueryService;
    public BattleSightRegistrationService sightRegistrationService;
    public BattleHeroAssistService heroAssistService;
    public BattleHurtRuleService hurtRuleService;
    public BattleUnitEventBridgeService unitEventBridgeService;
    public BattleGuideEventService guideEventService;
    public BattleMovementAppService movementAppService;
    public BattleEffectChainService effectChainService;
    public BattleMapNpcManager mapNpcManager;

    public BattleTickDispatcher tickDispatcher;
    public BattleActorRuntime actorRuntime;
    public BattleEffectChainFacade effectChainFacade;
    public BattleLifecycleCoordinator lifecycleCoordinator;
    public BattleFinishRulesService finishRules;
    public BattleHeartbeatTickSystem heartbeatTickSystem;
    public BattleSeed seed;

    @Inject
    public BattleGraphInitializer(BattleSeed seed,
        BattleConfigLookup configLookup,
        NavMapManager navMapManager, SceneFunctionSwitchManager functionSwitch,
        UnitRegistry unitRegistry, BattlePlayerRuntimeService playerRuntimeService,
        BattleRuntimeState runtimeState, BattleRuntimeStateDao stateDao,
        BattleRuntimeContext runtimeContext,
        RobotSkillMemory robotSkillMemory, UnitTable unitTable, BattleDataSource datasource,
        BattleEffectChainAccessImpl effectChainAccess, BattleUnitSpaceLookupImpl unitSpaceLookup,
        BattleGuideAccessImpl guideAccess, BattleCommandAccessImpl commandAccess,
        BattleLifecycleAccessImpl lifecycleAccess, BattlePlayerIntentLookupImpl playerIntentLookup,
        BattleNotifyGatewayHandle notifyHandle, BattleMessageGatewayHandle messageHandle,
        BattleLookupGatewayImpl lookupGateway, UnitCapabilityProviderAccess capabilityProvider,
        BattleUnitCombatService combatService, BattleUnitMovementService movementService,
        BattleUnitBehaviorService behaviorService,
        BattleUnitCapabilityGatewayImpl unitCapabilityGateway, BattleCapabilityBundle bundle,
        BattleThreadContext threadContext, BattleTickDispatcher tickDispatcher,
        BattleActorRuntime actorRuntime,
        BattleEffectManager graphEffectManager,
        PassiveSkillManager graphPassiveSkillManager,
        RobotAiSystem graphRobotAiSystem,
        SightSystem graphSightSystem,
        ActionStateSyncSystem graphActionStateSyncSystem,
        BattlePassiveTickSystem graphPassiveTickSystem,
        SkillStateSyncSystem graphSkillStateSyncSystem,
        MovementSyncSystem graphMovementSyncSystem,
        BattleSpawnSystem graphSpawnSystem,
        BattleWorldLifecycleService graphWorldLifecycleService,
        BattleUnitTickSystem graphUnitTickSystem,
        BattleEffectTickSystem graphEffectTickSystem,
        BattleSightTickSystem graphSightTickSystem,
        BattleRobotAiTickSystem graphRobotAiTickSystem,
        BattleReconnectSnapshotService graphReconnectSnapshotService,
        BattleFinishRulesService finishRules, BattleGoodsRuleService graphGoodsRuleService,
        BattleHurtRuleService graphHurtRuleService, BattleNotifyService graphNotifyService,
        BattleSpecializedLifecycle graphSpecializedLifecycle,
                BattleMovementAppService graphMovementAppService, BattleAiFactory graphBattleAiFactory,
            BattleEffectChainFacade graphBattleEffectChainFacade,
            BattleEffectChainService graphBattleEffectChainService,
            BattleEffectFactory graphBattleEffectFactory, BattleGuideEventService graphBattleGuideEventService,
            BattleHeroAiQueryService graphBattleHeroAiQueryService,
            BattleHeroAssistService graphBattleHeroAssistService,
            BattleLifecycleCoordinator graphBattleLifecycleCoordinator,
            BattleLifecycleState graphBattleLifecycleState, BattleMapNpcManager graphBattleMapNpcManager,
            BattleMessageGatewayImpl graphBattleMessageGatewayImpl,
            BattlePlayerMembershipService graphBattlePlayerMembershipService,
            BattleRecoveryAppService graphBattleRecoveryAppService,
            BattleSightRegistrationService graphBattleSightRegistrationService,
            BattleSpaceService graphBattleSpaceService,
            BattleUnitEventBridgeService graphBattleUnitEventBridgeService,
            BattleUnitFactory graphBattleUnitFactory,
            BattleUnitAccessFallbackService graphBattleUnitAccessFallbackService,
        BuffManagerFactory graphBuffManagerFactory, BattleHeartbeatTickSystem graphHeartbeatTickSystem,
        DamageService damageService, GameUnitQueryService gameUnitQueryService,
        PlayerRegistry playerRegistry, SightNotifyService sightNotifyService) {
        this.damageService = damageService;
        gameUnitQueryService.bindAccessFallback(graphBattleUnitAccessFallbackService);
        playerRuntimeService.bindPlayerRegistry(playerRegistry);
        graphSightSystem.bindSightNotifyService(sightNotifyService);
        behaviorService.bindCombatService(combatService);
        behaviorService.bindMovementService(movementService);
        damageService.bindCombatService(combatService);
        this.finishRules = finishRules;
        this.heartbeatTickSystem = graphHeartbeatTickSystem;
        this.seed = seed;
        this.movementAppService = graphMovementAppService;
        this.effectChainAccess = effectChainAccess;
        this.unitSpaceLookup = unitSpaceLookup;
        this.guideAccess = guideAccess;
        this.commandAccess = commandAccess;
        this.lifecycleAccess = lifecycleAccess;
        this.playerIntentLookup = playerIntentLookup;
        this.notifyHandle = notifyHandle;
        this.messageHandle = messageHandle;
        this.lookupGateway = lookupGateway;
        this.capabilityProvider = capabilityProvider;
        this.combatService = combatService;
        this.movementService = movementService;
        this.behaviorService = behaviorService;
        this.unitCapabilityGateway = unitCapabilityGateway;
        this.bundle = bundle;
        this.threadContext = threadContext;
        specializedLifecycle = graphSpecializedLifecycle;
        this.configLookup = configLookup;
        this.skillConfig = configLookup.getSkillConfig();
        this.unitConfig = configLookup.getUnitConfig();
        this.robotAiConfig = configLookup.getRobotAiConfig();
        this.passiveSkillConfig = configLookup.getPassiveSkillConfig();
        this.guideHurtBuildConfig = configLookup.getGuideHurtBuildConfig();
        this.mapObjConfig = configLookup.getMapObjConfig();
        this.altarBornNpcConfig = configLookup.getAltarBornNpcConfig();
        this.commonWildMonsterConfig = configLookup.getCommonWildMonsterConfig();
        this.guideBornNpcConfig = configLookup.getGuideBornNpcConfig();
        this.mapBaseConfig = configLookup.getMapBaseConfig();

        this.playerRuntimeService = playerRuntimeService;
        this.runtimeState = runtimeState;
        this.stateDao = stateDao;
        this.runtimeContext = runtimeContext;
        this.robotSkillMemory = robotSkillMemory;
        this.effectFactory = graphBattleEffectFactory;
        effectFactory.bindCapabilityProvider(capabilityProvider);
        effectFactory.bindAccessFallback(graphBattleUnitAccessFallbackService);
        effectFactory.bindDamageService(damageService);
        skillFactory = new BattleSkillFactory(effectFactory, graphBattleUnitAccessFallbackService);
        this.aiFactory = graphBattleAiFactory;
        guideAccess.bindCapabilityBundle(bundle);
        capabilityProvider.bindBundle(bundle);
        capabilityProvider.bindBuffManagerFactory(graphBuffManagerFactory);
        bundle.bindUnitTable(unitTable);
        this.unitFactory = graphBattleUnitFactory;
        this.unitRegistry = unitRegistry;
        this.lifecycleState = graphBattleLifecycleState;

        this.effectManager = graphEffectManager;
        this.passiveSkillManager = graphPassiveSkillManager;
        this.robotAiSystem = graphRobotAiSystem;
        this.sightSystem = graphSightSystem;
        this.playerMembershipService = graphBattlePlayerMembershipService;
        this.actionStateSyncSystem = graphActionStateSyncSystem;
        this.passiveTickSystem = graphPassiveTickSystem;
        this.skillStateSyncSystem = graphSkillStateSyncSystem;
        this.movementSyncSystem = graphMovementSyncSystem;
        this.spawnSystem = graphSpawnSystem;
        this.spaceService = graphBattleSpaceService;
        goodsRuleService = graphGoodsRuleService;
        this.worldLifecycleService = graphWorldLifecycleService;
        this.unitTickSystem = graphUnitTickSystem;
        this.effectTickSystem = graphEffectTickSystem;
        this.sightTickSystem = graphSightTickSystem;
        this.robotAiTickSystem = graphRobotAiTickSystem;
        notifyService = graphNotifyService;
        this.reconnectSnapshotService = graphReconnectSnapshotService;
        this.heroAiQueryService = graphBattleHeroAiQueryService;
        this.sightRegistrationService = graphBattleSightRegistrationService;
        hurtRuleService = graphHurtRuleService;
        this.unitEventBridgeService = graphBattleUnitEventBridgeService;
        this.heroAssistService = graphBattleHeroAssistService;
        this.guideEventService = graphBattleGuideEventService;
        this.effectChainService = graphBattleEffectChainService;
        this.mapNpcManager = graphBattleMapNpcManager;

        this.tickDispatcher = tickDispatcher;
        this.actorRuntime = actorRuntime;
        this.messageGateway = graphBattleMessageGatewayImpl;
        notifyGateway = new BattleNotifyGatewayImpl(sightSystem, notifyService, actionStateSyncSystem,
            skillStateSyncSystem, unitEventBridgeService,
            seed.getBattleOutbound(), seed.getBattleUnicastOutbound());
        this.effectChainFacade = graphBattleEffectChainFacade;
        this.lifecycleCoordinator = graphBattleLifecycleCoordinator;
        partialGateway = new BattlePartialCapabilityGatewayImpl(spaceService, hurtRuleService,
            effectChainFacade, runtimeContext, playerRuntimeService, sightSystem, unitFactory,
            aiFactory, effectFactory, combatService);
        this.battleRecoveryAppService = graphBattleRecoveryAppService;

    }

    /**
     * 执行全部后置 bind 并把装配结果注入根对象。
     *
     * @param session 本场战斗根对象
     */
    public void initialize(BattleSession session) {
        messageHandle.bindMessageGateway(messageGateway);
        notifyHandle.bindNotifyGateway(notifyGateway);
        this.tickDispatcher.bindActorTickDelegate(new ActorTickDelegate(lifecycleCoordinator));
        this.tickDispatcher.bindHeartbeatDelegate(new SessionHeartbeatDelegate(session));
        guideAccess.bindPartialGateway(partialGateway);
        commandAccess.bindDependencies(bundle, heroAiQueryService,
            notifyService, playerRuntimeService, worldLifecycleService,
            spawnSystem, sightSystem, reconnectSnapshotService,
            unitRegistry, sightRegistrationService, robotSkillMemory,
            playerMembershipService, effectManager);
        effectChainAccess.bindDependencies(effectChainFacade, bundle,
            passiveSkillManager, sightSystem, unitFactory,
            aiFactory, effectFactory);
        unitSpaceLookup.bindDependencies(partialGateway, lookupGateway,
            commandAccess, mapNpcManager);
        playerIntentLookup.bindDependencies(commandAccess,
            lookupGateway, playerRuntimeService, heroAiQueryService);
        lifecycleAccess.bindDependencies(battleRecoveryAppService,
            commandAccess, partialGateway, heroAssistService,
            reconnectSnapshotService, runtimeContext.getBattleId());
        lifecycleCoordinator.bindDependencies(tickDispatcher,
            specializedLifecycle, stateDao, lookupGateway,
            threadContext);
        if (movementAppService != null) {
            session.setMovementAppService(movementAppService);
        }
        if (guideAccess.supportsGuideBattleSpecialization()) {
            session.getCapabilityBundle().enableGuideBattleEventRule();
        }
        applyRuntimeParameters(session);
    }

    /** 由图入参一次性注入运行期参数，取代 BattleSessionRuntimeFactory 的 setter 兜底。 */
    private void applyRuntimeParameters(BattleSession session) {
        session.setFinishRules(finishRules);
        if (seed.getBattleInfo() != null) {
            runtimeState.setBattleInfo(seed.getBattleInfo());
        }
        if (seed.getMapId() != null) {
            session.setMapId(seed.getMapId());
        }
        if (seed.getRandomSeed() > 0L) {
            session.setRandomSeed(seed.getRandomSeed());
        }
        if (seed.getNavMap() != null) {
            session.setNavMap(seed.getNavMap());
        }
        if (seed.getBattleOutbound() != null) {
            session.setBattleOutbound(seed.getBattleOutbound());
        }
        if (seed.getBattleUnicastOutbound() != null) {
            session.setBattleUnicastOutbound(seed.getBattleUnicastOutbound());
        }
        if (seed.getPlayerBattleStatsProvider() != null) {
            session.setPlayerBattleStatsProvider(seed.getPlayerBattleStatsProvider());
        }
        // 心跳委托 SHALL 在图初始化阶段（本场 session 已存在）接线，SHALL NOT 由 BattleSeed 携带。
        session.setHeartbeatTickDelegate(new BattlePhaseHeartbeatDelegate(heartbeatTickSystem));
    }
}
