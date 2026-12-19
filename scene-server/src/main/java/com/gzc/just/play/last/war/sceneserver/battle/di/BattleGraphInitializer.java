package com.gzc.just.play.last.war.sceneserver.battle.di;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.ai.factory.BattleAiFactory;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSkillMemory;
import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleUnitCombatService;
import com.gzc.just.play.last.war.sceneserver.battle.effect.BattleEffectChainFacade;
import com.gzc.just.play.last.war.sceneserver.battle.effect.BattleEffectChainService;
import com.gzc.just.play.last.war.sceneserver.battle.effect.BattleEffectManager;
import com.gzc.just.play.last.war.sceneserver.battle.finish.BattleFinishRulesService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleActorRuntime;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleLifecycleCoordinator;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleLifecycleState;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleMapNpcManager;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleRuntimeContext;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSpecializedLifecycle;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleThreadContext;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleTickDispatcher;
import com.gzc.just.play.last.war.sceneserver.battle.manager.DefaultSpecializedLifecycle;
import com.gzc.just.play.last.war.sceneserver.battle.manager.GuideSpecializedLifecycle;
import com.gzc.just.play.last.war.sceneserver.battle.manager.NullPlayerBattleStatsProvider;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleRuntimeState;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.move.BattleUnitMovementService;
import com.gzc.just.play.last.war.sceneserver.battle.space.BattleSpaceService;
import com.gzc.just.play.last.war.sceneserver.battle.system.ActionStateSyncSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleEffectTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleGoodsRuleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleGuideEventService;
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
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitBehaviorService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitEventBridgeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroService;
import com.gzc.just.play.last.war.sceneserver.battle.system.MovementSyncSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.RobotAiSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillStateSyncSystem;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCommandAccessImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookupImpl;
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
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitCapabilityGatewayImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookupImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleWorldLifecycleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitTableDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.PlayerBindingTable;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitCapabilityProvider;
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
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillManager;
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
 * <p>{@link #forStandalone} 仅供直接 new 根对象的历史测试路径使用，
 * 属过渡形态，SHALL 随批 5 测试夹具收敛到 {@code BattleSessions.create} 一并删除。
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
    public BattleSkillFactory skillFactory;
    public BattleAiFactory aiFactory;
    public BattleUnitFactory unitFactory;
    public UnitRegistry unitRegistry;
    /** 运行态共享容器：根对象与 L0 承载者持有同一实例。 */
    public BattleRuntimeState runtimeState;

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
    public UnitCapabilityProvider capabilityProvider;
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
    public BattleSeed seed;

    @Inject
    public BattleGraphInitializer(BattleSeed seed,
        BattleConfigLookup configLookup,
        NavMapManager navMapManager, SceneFunctionSwitchManager functionSwitch,
        UnitRegistry unitRegistry, BattlePlayerRuntimeService playerRuntimeService,
        BattleRuntimeState runtimeState, BattleRuntimeContext runtimeContext,
        RobotSkillMemory robotSkillMemory, UnitTable unitTable, BattleDataSource datasource,
        BattleEffectChainAccessImpl effectChainAccess, BattleUnitSpaceLookupImpl unitSpaceLookup,
        BattleGuideAccessImpl guideAccess, BattleCommandAccessImpl commandAccess,
        BattleLifecycleAccessImpl lifecycleAccess, BattlePlayerIntentLookupImpl playerIntentLookup,
        BattleNotifyGatewayHandle notifyHandle, BattleMessageGatewayHandle messageHandle,
        BattleLookupGatewayImpl lookupGateway, UnitCapabilityProvider capabilityProvider,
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
        BattleMovementAppService graphMovementAppService) {
        this.finishRules = finishRules;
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
        specializedLifecycle = graphSpecializedLifecycle != null ? graphSpecializedLifecycle
            : (seed.getBattleType() == SceneBattleType.GUIDE1
                ? new GuideSpecializedLifecycle() : new DefaultSpecializedLifecycle());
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
        this.runtimeContext = runtimeContext;
        this.robotSkillMemory = robotSkillMemory;
        effectFactory = new BattleEffectFactory();
        effectFactory.bindCapabilityProvider(capabilityProvider);
        skillFactory = new BattleSkillFactory(effectFactory);
        aiFactory = new BattleAiFactory();
        guideAccess.bindCapabilityBundle(bundle);
        capabilityProvider.bindBundle(bundle);
        bundle.bindCapabilityProvider(capabilityProvider);
        bundle.bindUnitTable(unitTable);
        unitFactory = new BattleUnitFactory(bundle);
        this.unitRegistry = unitRegistry;
        lifecycleState = new BattleLifecycleState();

        this.effectManager = graphEffectManager != null ? graphEffectManager : new BattleEffectManager(lookupGateway);
        this.passiveSkillManager = graphPassiveSkillManager != null ? graphPassiveSkillManager
            : new PassiveSkillManager(lookupGateway, configLookup, effectChainAccess,
            notifyHandle);
        this.robotAiSystem = graphRobotAiSystem != null ? graphRobotAiSystem
            : new RobotAiSystem(playerRuntimeService.getPlayerRegistry(), unitRegistry);
        this.sightSystem = graphSightSystem != null ? graphSightSystem
            : new SightSystem(notifyHandle, lookupGateway, lookupGateway, configLookup,
            effectChainAccess,
            playerRuntimeService.getPlayerRegistry(), unitRegistry);
        playerMembershipService = new BattlePlayerMembershipService(playerRuntimeService, sightSystem, robotAiSystem);
        this.actionStateSyncSystem = graphActionStateSyncSystem != null ? graphActionStateSyncSystem
            : new ActionStateSyncSystem(notifyHandle, sightSystem);
        this.passiveTickSystem = graphPassiveTickSystem != null ? graphPassiveTickSystem
            : new BattlePassiveTickSystem(lookupGateway, passiveSkillManager, unitRegistry,
            actionStateSyncSystem);
        this.skillStateSyncSystem = graphSkillStateSyncSystem != null ? graphSkillStateSyncSystem
            : new SkillStateSyncSystem(notifyHandle, lookupGateway, sightSystem);
        this.movementSyncSystem = graphMovementSyncSystem != null ? graphMovementSyncSystem
            : new MovementSyncSystem(notifyHandle, unitSpaceLookup, sightSystem);
        this.spawnSystem = graphSpawnSystem != null ? graphSpawnSystem
            : new BattleSpawnSystem(lookupGateway, configLookup, unitSpaceLookup,
            effectChainAccess, notifyHandle,
            guideAccess, playerRuntimeService.getPlayerRegistry(), unitRegistry, functionSwitch);
        spaceService = new BattleSpaceService(unitSpaceLookup, unitRegistry);
        goodsRuleService = graphGoodsRuleService;
        this.worldLifecycleService = graphWorldLifecycleService != null ? graphWorldLifecycleService
            : new BattleWorldLifecycleService(configLookup, notifyHandle,
            effectChainAccess, lookupGateway,
            unitRegistry, playerRuntimeService.getPlayerRegistry(), passiveSkillManager, robotAiSystem, sightSystem,
            movementSyncSystem, actionStateSyncSystem, skillStateSyncSystem);
        this.unitTickSystem = graphUnitTickSystem != null ? graphUnitTickSystem
            : new BattleUnitTickSystem(lookupGateway, unitSpaceLookup, effectChainAccess,
            configLookup,
            messageHandle, notifyHandle, unitRegistry, worldLifecycleService, skillStateSyncSystem,
            actionStateSyncSystem, movementSyncSystem);
        this.effectTickSystem = graphEffectTickSystem != null ? graphEffectTickSystem
            : new BattleEffectTickSystem(lookupGateway, effectManager);
        this.sightTickSystem = graphSightTickSystem != null ? graphSightTickSystem
            : new BattleSightTickSystem(lookupGateway, sightSystem, playerRuntimeService, unitRegistry);
        this.robotAiTickSystem = graphRobotAiTickSystem != null ? graphRobotAiTickSystem
            : new BattleRobotAiTickSystem(lookupGateway, robotAiSystem);
        notifyService = graphNotifyService != null ? graphNotifyService
            : new BattleNotifyService(notifyHandle, sightSystem, unitRegistry, unitConfig,
                playerRuntimeService.getPlayerRegistry());
        this.reconnectSnapshotService = graphReconnectSnapshotService != null ? graphReconnectSnapshotService
            : new BattleReconnectSnapshotService(seed.getBattleId(),
            notifyHandle, playerRuntimeService, lookupGateway, new NullPlayerBattleStatsProvider());
        heroAiQueryService = new BattleHeroAiQueryService(
            playerRuntimeService, lookupGateway);
        sightRegistrationService = new BattleSightRegistrationService(
            playerRuntimeService, lookupGateway, sightSystem);
        hurtRuleService = graphHurtRuleService != null ? graphHurtRuleService
            : new BattleHurtRuleService(lookupGateway);
        unitEventBridgeService = new BattleUnitEventBridgeService(unitSpaceLookup, guideAccess,
            notifyHandle,
            lifecycleAccess, playerIntentLookup, lookupGateway, notifyService, spawnSystem);
        heroAssistService = new BattleHeroAssistService(lookupGateway, lookupGateway,
            unitEventBridgeService, seed.getBattleUnicastOutbound());
        guideEventService = new BattleGuideEventService(guideAccess, lookupGateway, playerIntentLookup,
            configLookup);
        effectChainService = new BattleEffectChainService(configLookup, effectChainAccess,
            unitSpaceLookup);
        mapNpcManager = new BattleMapNpcManager(lookupGateway, unitSpaceLookup, effectChainAccess,
            configLookup,
            notifyHandle, lifecycleAccess, worldLifecycleService, spawnSystem, navMapManager);

        // 图路径由图构造并注入 tick 分发器 / actor；standalone 测试路径无图，
        // 沿用装配器内已构造的 7 个 tick 阶段补齐，随批 4 删装配器一并移除。
        this.tickDispatcher = tickDispatcher != null ? tickDispatcher
            : new BattleTickDispatcher(robotAiTickSystem, unitTickSystem, effectTickSystem,
                passiveTickSystem, spawnSystem, sightTickSystem, reconnectSnapshotService);
        this.actorRuntime = actorRuntime != null ? actorRuntime
            : new BattleActorRuntime(threadContext, this.tickDispatcher);
        messageGateway = new BattleMessageGatewayImpl(this.actorRuntime, playerMembershipService,
            seed.getBattleId());
        notifyGateway = new BattleNotifyGatewayImpl(sightSystem, notifyService, actionStateSyncSystem,
            skillStateSyncSystem, unitEventBridgeService,
            seed.getBattleOutbound(), seed.getBattleUnicastOutbound());
        effectChainFacade = new BattleEffectChainFacade(threadContext, effectChainService);
        lifecycleCoordinator = new BattleLifecycleCoordinator(this.actorRuntime,
            playerMembershipService, unitRegistry, datasource, lifecycleState);
        partialGateway = new BattlePartialCapabilityGatewayImpl(spaceService, hurtRuleService,
            effectChainFacade, runtimeContext, playerRuntimeService, sightSystem, unitFactory,
            aiFactory, effectFactory, combatService);
        battleRecoveryAppService = new BattleRecoveryAppService(notifyService, bundle,
            new GameUnitQueryService(), new GameUnitTableDao(), new HeroService(),
            new GameObjectService());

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
            specializedLifecycle, runtimeState, lookupGateway,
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
        if (seed.getHeartbeatTickDelegate() != null) {
            session.setHeartbeatTickDelegate(seed.getHeartbeatTickDelegate());
        }
    }

    public static BattleGraphInitializer forStandalone(BattleSeed seed) {
        BattleConfigLookup standaloneConfig = new BattleConfigLookupImpl(new UnitConfigManager(),
            new SkillConfigManager(), new RobotAiConfigManager(), new PassiveSkillConfigManager(),
            new MapObjConfigManager(), new AltarBornNpcConfigManager(),
            new CommonWildMonsterConfigManager(), new GuideHurtBuildConfigManager(),
            new GuideBornNpcConfigManager(), new MapBaseConfigManager());
        UnitTable standaloneUnitTable = new UnitTable();
        PlayerBindingTable standaloneBindingTable = new PlayerBindingTable();
        BattleDataSource standaloneDatasource = new BattleDataSource(standaloneUnitTable, standaloneBindingTable);
        UnitRegistry standaloneUnitRegistry = new UnitRegistry(standaloneConfig.getSkillConfig(),
            new BattleIdSupplier(seed), new BattleSkillFactory(new BattleEffectFactory()), standaloneUnitTable);
        BattlePlayerRuntimeService standalonePlayerService =
            new BattlePlayerRuntimeService(standaloneBindingTable);
        BattleRuntimeState standaloneState = new BattleRuntimeState();
        BattleRuntimeContext standaloneContext =
            new BattleRuntimeContext(seed.getBattleId(), seed.getMiniBattleObjNum());
        RobotSkillMemory standaloneSkillMemory = new RobotSkillMemory();
        UnitCapabilityProvider standaloneProvider = new UnitCapabilityProvider();
        BattleEffectChainAccessImpl standaloneEffectChain = new BattleEffectChainAccessImpl();
        BattleUnitSpaceLookupImpl standaloneSpace = new BattleUnitSpaceLookupImpl();
        BattleGuideAccessImpl standaloneGuide = new BattleGuideAccessImpl(seed);
        BattleCommandAccessImpl standaloneCommand = new BattleCommandAccessImpl();
        BattleLifecycleAccessImpl standaloneLifecycle = new BattleLifecycleAccessImpl();
        BattlePlayerIntentLookupImpl standaloneIntent = new BattlePlayerIntentLookupImpl();
        BattleNotifyGatewayHandle standaloneNotifyHandle = new BattleNotifyGatewayHandle();
        BattleMessageGatewayHandle standaloneMessageHandle = new BattleMessageGatewayHandle();
        BattleLookupGatewayImpl standaloneLookup = new BattleLookupGatewayImpl(standaloneUnitRegistry,
            standalonePlayerService, standaloneState, standaloneContext, standaloneSkillMemory, seed);
        BattleUnitCombatService standaloneCombat = new BattleUnitCombatService(standaloneProvider);
        BattleUnitMovementService standaloneMovement = new BattleUnitMovementService(standaloneProvider);
        BattleUnitBehaviorService standaloneBehavior = new BattleUnitBehaviorService();
        BattleUnitCapabilityGatewayImpl standaloneCapabilityGateway =
            new BattleUnitCapabilityGatewayImpl(standaloneCombat, standaloneMovement, standaloneBehavior);
        BattleCapabilityBundle standaloneBundle = new BattleCapabilityBundle(
            standaloneCapabilityGateway, standaloneCapabilityGateway, standaloneCapabilityGateway,
            standaloneLookup, standaloneSpace, standaloneMessageHandle, standaloneIntent,
            standaloneLookup, standaloneConfig, standaloneLookup, standaloneEffectChain,
            standaloneLifecycle, standaloneNotifyHandle, standaloneNotifyHandle, standaloneGuide,
            standaloneCommand);
        BattleGraphInitializer standalone = new BattleGraphInitializer(seed, standaloneConfig, null,
            SceneFunctionSwitchManager.allEnabled(), standaloneUnitRegistry,
            standalonePlayerService, standaloneState, standaloneContext,
            standaloneSkillMemory, standaloneUnitTable, standaloneDatasource,
            standaloneEffectChain, standaloneSpace, standaloneGuide, standaloneCommand,
            standaloneLifecycle, standaloneIntent, standaloneNotifyHandle, standaloneMessageHandle,
            standaloneLookup, standaloneProvider, standaloneCombat, standaloneMovement,
            standaloneBehavior, standaloneCapabilityGateway, standaloneBundle,
            new BattleThreadContext(seed.getBattleId(), seed.getBattleName()), null, null,
            null, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
            null, null, null, null, null, null);
        return standalone;
    }
}
