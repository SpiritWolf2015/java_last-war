package com.gzc.just.play.last.war.sceneserver.battle.manager;

import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.LongConsumer;
import java.util.function.LongFunction;

import com.google.protobuf.Message;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.HeroAiState;
import com.gzc.just.play.last.war.sceneserver.ai.factory.BattleAiFactory;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSkillMemory;
import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleUnitCombatService;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleAssembler;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleSeed;
import com.gzc.just.play.last.war.sceneserver.battle.effect.BattleEffectChainFacade;
import com.gzc.just.play.last.war.sceneserver.battle.effect.BattleEffectChainService;
import com.gzc.just.play.last.war.sceneserver.battle.effect.BattleEffectManager;
import com.gzc.just.play.last.war.sceneserver.battle.finish.BattleFinishRulesService;
import com.gzc.just.play.last.war.sceneserver.battle.finish.BattleFinishSink;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleRuntimeState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.move.BattleUnitMovementService;
import com.gzc.just.play.last.war.sceneserver.battle.move.MoveRejectStateSyncService;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageRouter;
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
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleRobotAiTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSightRegistrationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSightTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSpawnSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitBehaviorService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitEventBridgeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.MovementSyncSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.RobotAiSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillStateSyncSystem;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCommandAccessImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookupImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleLifecycleAccessImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleLookupGatewayImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMessageGatewayImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGatewayImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePartialCapabilityGatewayImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerMembershipService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerRuntimeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitCapabilityGatewayImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookupImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleWorldLifecycleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.PlayerRegistry;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;
import com.gzc.just.play.last.war.sceneserver.config.NextEffectCfg;
import com.gzc.just.play.last.war.sceneserver.effect.factory.BattleEffectFactory;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.factory.BattleUnitFactory;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillManager;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;

/**
 * 战斗会话类，封装一个战斗的游戏逻辑处理
 * 每个战斗会话对应一个虚拟线程
 */
public class BattleSession {

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleSession.class);

    /** 配置查询能力：由装配器注入，替代原先散落的 10 个配置字段。 */
    private BattleConfigLookupImpl configLookup;

    /** 单位能力发布承载者：由装配器早构造，作为效果 bindBattleContext 的能力视图。 */
    private BattleCapabilityBundle capabilityBundle;

    /** 本场战斗的机器人行为树运行时状态容器，由图提供、随战斗对象图创建与释放。 */
    private RobotSkillMemory robotSkillMemory;

    private final long battleId;

    private final String battleName;

    /** 战斗运行态共享容器：由图提供，根对象与 L0 承载者持有同一实例。 */
    private BattleRuntimeState runtimeState;

    /** battle 线程上下文：承接 inbox、owner 线程与运行状态，门禁与 actor 共享。 */
    private BattleThreadContext threadContext;

    /** battle 生命周期运行态：状态机、tick 计数与调试节流。 */
    private BattleLifecycleState lifecycleState;

    /** tick 分发对象：持有各 phase 系统，作为 actor 主循环的 tick 入口。 */
    private BattleTickDispatcher tickDispatcher;

    /** battle actor 运行时：承接 inbox、虚拟线程循环与线程门禁。 */
    private BattleActorRuntime actorRuntime;

    /** battle 生命周期总编排器：统一承接状态机、总 tick 顺序与停机清理。 */
    private BattleLifecycleCoordinator lifecycleCoordinator;

    /** 单位空间落点承载者：导航网格状态的权威持有者。 */
    private BattleUnitSpaceLookupImpl unitSpaceLookup;

    /** battle 运行时上下文：统一承接随机源与战斗内序列生成。 */
    private BattleRuntimeContext runtimeContext;

    /** 玩家运行态 / 英雄运行态服务。 */
    private BattlePlayerRuntimeService playerRuntimeService;

    /** 效果运行时工厂：承接各 effect 与 PassiveSkillInstance 的创建。 */
    private BattleEffectFactory effectFactory;

    /** AI 运行时工厂：承接 AiBehaviorService 的创建。 */
    private BattleAiFactory aiFactory;

    /** 单位运行时工厂：承接 Hero / NPC 的创建，依赖由本场战斗注入。 */
    private BattleUnitFactory unitFactory;

    /** 战斗世界对象注册表（units + 关联 manager + unit->session 反查）。 */
    private UnitRegistry unitRegistry;

    /** 战斗内系统：效果调度器（EffectMgr）。 */
    private BattleEffectManager effectManager;

    /** 战斗结束规则判定（per-battle 实例，由 factory 每场 new 后注入）。 */
    private BattleFinishRulesService finishRules;

    /** 移动拒绝状态回显（per-battle 实例，由 factory 每场 new 后注入）。 */
    private MoveRejectStateSyncService moveRejectStateSyncService;

    /** 移动入口编排（per-battle 实例，由 factory 每场 new 后注入）。 */
    private BattleMovementAppService movementAppService;

    /** 战斗结束出口（由 BattleService 注册）。 */
    private BattleFinishSink battleFinishSink;

    /** 单位生命周期能力承载者：结束规则与结束出口的装配期转发目标。 */
    private BattleLifecycleAccessImpl lifecycleAccess;

    /** 战斗内系统：被动技能管理器（对齐 C++ CSSPassiveSkillMgr）。 */
    private PassiveSkillManager passiveSkillManager;

    /** 战斗内系统：机器人 AI 行为树 tick。 */
    private RobotAiSystem robotAiSystem;

    /** 消息入站能力承载者：由装配器注入，根对象只做单行委托。 */
    private BattleMessageGatewayImpl messageGateway;

    /** 出站 / 通知能力承载者：由装配器注入，根对象只做单行委托。 */
    private BattleNotifyGatewayImpl notifyGateway;

    /** 由装配期绑定：owner 线程 100ms 心跳节拍的委托。 */
    private LongConsumer heartbeatTickDelegate = new NoopLongConsumer();

    // 出站广播（GS->GC），用于 tick 内同步
    private BattleOutbound battleOutbound;

    // 单播回包（GS->GC），用于视野增量等定向同步
    private BattleUnicastOutbound battleUnicastOutbound;

    /** playerGuid -> BattleUserInfo 查询入口（用于重连补包和战斗内统计）。 */
    private LongFunction<BattleUserInfo> playerBattleStatsProvider = new NullPlayerBattleStatsProvider();

    /** 对齐 C++ `m_eBattleState`：战斗业务状态，与 C++ `ESSBattleState` 对应。 */
    private BattleState battleState = BattleState.SELECTING_HERO;

    /** 战斗内系统：AOI/视野增量。 */
    private SightSystem sightSystem;

    /** 玩家成员与离场联动清理服务。 */
    private BattlePlayerMembershipService playerMembershipService;

    /** 战斗内系统：动作状态同步（Dead/Reliving 等）。 */
    private ActionStateSyncSystem actionStateSyncSystem;

    /** 被动 tick 阶段系统：统一驱动被动心跳与被动后的动作态补同步。 */
    private BattlePassiveTickSystem passiveTickSystem;

    /** 战斗内系统：技能态同步（Prepare/Releasing/Using/Lasting）。 */
    private SkillStateSyncSystem skillStateSyncSystem;

    /** 战斗内系统：移动同步。 */
    private MovementSyncSystem movementSyncSystem;

    /** 出生/刷新系统。 */
    private BattleSpawnSystem spawnSystem;

    /** 地图与 NPC 管理器（对齐 C++ 5.9 节）。 */
    private BattleMapNpcManager mapNpcManager;

    /** battle 级空间放置与碰撞服务。 */
    private BattleSpaceService spaceService;

    /** battle 内 goods 规则服务：统一承接 buy/sell/move 的规则执行与 runtime 变化。 */
    private BattleGoodsRuleService goodsRuleService;

    /** 战斗世界生命周期服务。 */
    private BattleWorldLifecycleService worldLifecycleService;

    /** 单位主流水线系统：统一驱动 unit heartbeat、技能、状态同步、移动同步与生命周期扫尾。 */
    private BattleUnitTickSystem unitTickSystem;

    /** 效果 tick 阶段系统：统一驱动 battle 级效果心跳。 */
    private BattleEffectTickSystem effectTickSystem;

    /** 视野 tick 阶段系统：统一驱动 AOI/视野增量心跳。 */
    private BattleSightTickSystem sightTickSystem;

    /** 机器人 AI tick 阶段系统：统一驱动 battle 内 AI 行为树心跳。 */
    private BattleRobotAiTickSystem robotAiTickSystem;

    /** 战斗协议通知服务。 */
    private BattleNotifyService notifyService;
    private BattleReconnectSnapshotService reconnectSnapshotService;
    private BattleHeroAiQueryService heroAiQueryService;
    private BattleSightRegistrationService sightRegistrationService;
    private BattleHeroAssistService heroAssistService;

    /** 战斗单位逻辑服务（无状态，本场一份）：由装配器注入，承载者持有同一实例。 */
    private BattleUnitCombatService combatService;

    /** 战斗单位移动逻辑服务（无状态，本场一份）：由装配器注入，承载者持有同一实例。 */
    private BattleUnitMovementService movementService;
    private BattleUnitBehaviorService behaviorService;

    /** 单位战斗 / 移动 / 行为能力承载者：由装配器注入，根对象只做单行委托。 */
    private BattleUnitCapabilityGatewayImpl unitCapabilityGateway;

    /** 只读查询 / 身份 / 技能态能力承载者：由装配器注入，根对象只做单行委托。 */
    private BattleLookupGatewayImpl lookupGateway;

    /** 五接口部分能力委托者：由装配器注入，根对象只做单行委托。 */
    private BattlePartialCapabilityGatewayImpl partialGateway;

    /** battle 受击规则服务：统一承接 `CheckObjCanBeHurt` 与 guide 规则运行态。 */
    private BattleHurtRuleService hurtRuleService;

    /** 单位事件桥：承接 unit listener 与死亡回写。 */
    private BattleUnitEventBridgeService unitEventBridgeService;

    /** 引导事件服务：承接 guide step -> rule/spawn 的事件编排。 */
    private BattleGuideEventService guideEventService;

    /** 效果链展开服务。 */
    private BattleEffectChainService effectChainService;

    /** 效果链 facade：收敛线程门禁与递归深度控制。 */
    private BattleEffectChainFacade effectChainFacade;

    /** 兼容：缓存子类是否覆写了 4 参 addEffectsFromCfg。 */
    private Boolean overrideAddEffectsFromCfg4Args;

    /** 战斗命令入口承载者：由装配器早构造并注入能力集合。 */
    private BattleCommandAccessImpl commandAccess;

    // 战斗最大玩家数
    private final int maxPlayers = 10; // 默认最大玩家数为10

    /**
     * 动态单位 objguid 起点的默认值，与配置项
     * {@code lastwar.battle.mini-battle-obj-num} 的默认值保持一致；仅测试走两参构造时使用。
     * 取值必须大于所有地图配置里的静态 objIdx 最大值（当前为 111）。
     */
    public static final long DEFAULT_MINI_BATTLE_OBJ_NUM = 112L;

    /**
     * 构造函数
     * @param battleId 战斗ID
     * @param battleName 战斗名称
     */
    public BattleSession(long battleId, String battleName) {
        this(battleId, battleName, DEFAULT_MINI_BATTLE_OBJ_NUM);
    }

    public BattleSession(long battleId, String battleName, long miniBattleObjNum) {
        this.battleId = battleId;
        this.battleName = battleName;
        BattleSeed seed = new BattleSeed(battleId, battleName, miniBattleObjNum,
            SceneBattleType.MATCH, null, null);
        attachServices(BattleAssembler.forStandalone(this, seed));
    }
    /** 由 BattleComponent 的装配器一次性注入全部战斗级对象与进程级配置。 */
    public void attachServices(BattleAssembler assembler) {
        this.configLookup = (BattleConfigLookupImpl) assembler.configLookup;
        this.playerRuntimeService = assembler.playerRuntimeService;
        this.runtimeState = assembler.runtimeState;
        this.robotSkillMemory = assembler.robotSkillMemory;
        this.messageGateway = assembler.messageGateway;
        this.notifyGateway = assembler.notifyGateway;
        this.combatService = assembler.combatService;
        this.movementService = assembler.movementService;
        this.behaviorService = assembler.behaviorService;
        this.unitCapabilityGateway = assembler.unitCapabilityGateway;
        this.lookupGateway = assembler.lookupGateway;
        this.partialGateway = assembler.partialGateway;
        this.effectFactory = assembler.effectFactory;
        this.aiFactory = assembler.aiFactory;
        this.unitFactory = assembler.unitFactory;
        this.unitRegistry = assembler.unitRegistry;
        this.runtimeContext = assembler.runtimeContext;
        this.threadContext = assembler.threadContext;
        this.lifecycleState = assembler.lifecycleState;
        this.effectManager = assembler.effectManager;
        this.passiveSkillManager = assembler.passiveSkillManager;
        this.robotAiSystem = assembler.robotAiSystem;
        this.sightSystem = assembler.sightSystem;
        this.playerMembershipService = assembler.playerMembershipService;
        this.actionStateSyncSystem = assembler.actionStateSyncSystem;
        this.passiveTickSystem = assembler.passiveTickSystem;
        this.skillStateSyncSystem = assembler.skillStateSyncSystem;
        this.movementSyncSystem = assembler.movementSyncSystem;
        this.spawnSystem = assembler.spawnSystem;
        this.spaceService = assembler.spaceService;
        this.goodsRuleService = assembler.goodsRuleService;
        this.worldLifecycleService = assembler.worldLifecycleService;
        this.unitTickSystem = assembler.unitTickSystem;
        this.effectTickSystem = assembler.effectTickSystem;
        this.sightTickSystem = assembler.sightTickSystem;
        this.robotAiTickSystem = assembler.robotAiTickSystem;
        this.notifyService = assembler.notifyService;
        this.reconnectSnapshotService = assembler.reconnectSnapshotService;
        this.heroAiQueryService = assembler.heroAiQueryService;
        this.sightRegistrationService = assembler.sightRegistrationService;
        this.heroAssistService = assembler.heroAssistService;
        this.hurtRuleService = assembler.hurtRuleService;
        this.unitEventBridgeService = assembler.unitEventBridgeService;
        this.guideEventService = assembler.guideEventService;
        this.effectChainService = assembler.effectChainService;
        this.mapNpcManager = assembler.mapNpcManager;
        this.tickDispatcher = assembler.tickDispatcher;
        this.actorRuntime = assembler.actorRuntime;
        this.effectChainFacade = assembler.effectChainFacade;
        this.lifecycleCoordinator = assembler.lifecycleCoordinator;
        this.capabilityBundle = assembler.bundle;
        this.unitSpaceLookup = assembler.unitSpaceLookup;
        this.lifecycleAccess = assembler.lifecycleAccess;
        this.commandAccess = assembler.commandAccess;
        threadContext.bindCommandExecutor(new DirectCommandExecutor(this));
    }

    /**
     * 返回单位能力发布承载者，供运行期把根对象当作窄接口能力源使用的调用点取用。
     *
     * @return 本场战斗的单位能力源句柄
     */
    public BattleCapabilityBundle getCapabilityBundle() {
        return capabilityBundle;
    }

    /**
     * 战斗结束规则判定（对齐 C++ CSSBattle::CheckBattleFinish / CheckPlayTimeout）。
     *
     * 由 BattleSessionRuntimeFactory 每场 new 后注入；未装配时（单测直接 new BattleSession）返回 null，
     * 调用方按不做结束判定处理。
     */
    public BattleFinishRulesService getFinishRules() {
        return finishRules;
    }

    public void setFinishRules(BattleFinishRulesService finishRules) {
        if (finishRules != null) {
            this.finishRules = finishRules;
            lifecycleAccess.bindFinishRules(finishRules);
        }
    }

    /** 战斗级线程上下文（供装配期注入 per-battle service）。 */
    public BattleThreadContext getThreadContext() {
        return threadContext;
    }

    /** 玩家运行态服务（供装配期注入 per-battle service）。 */
    public BattlePlayerRuntimeService getPlayerRuntimeService() {
        return playerRuntimeService;
    }

    public MoveRejectStateSyncService getMoveRejectStateSyncService() {
        return moveRejectStateSyncService;
    }

    public void setMoveRejectStateSyncService(MoveRejectStateSyncService moveRejectStateSyncService) {
        if (moveRejectStateSyncService != null) {
            this.moveRejectStateSyncService = moveRejectStateSyncService;
        }
    }

    /**
     * 移动入口编排服务（per-battle 实例）。
     *
     * @return 本场的移动服务；未装配时为 null
     */
    public BattleMovementAppService getMovementAppService() {
        return movementAppService;
    }

    public void setMovementAppService(BattleMovementAppService movementAppService) {
        if (movementAppService != null) {
            this.movementAppService = movementAppService;
        }
    }

    /**
     * 玩家战斗统计查询入口（装配期由 factory 注入，运行期只读）。
     *
     * @return playerGuid -> BattleUserInfo 的函数；未装配时返回 null
     */
    public LongFunction<BattleUserInfo> getPlayerBattleStatsProvider() {
        return playerBattleStatsProvider;
    }

    /**
     * 注册战斗结束出口（由 BattleService 注册）：battle 线程内判定出结束条件后经此回调执行结束。
     */
    public void setBattleFinishSink(BattleFinishSink battleFinishSink) {
        this.battleFinishSink = battleFinishSink;
        lifecycleAccess.bindBattleFinishSink(battleFinishSink);
    }

    /**
     * battle 线程内请求结束战斗（facade：单行委托给已注册的出口）。
     */
    public void requestBattleFinish(int winnerCamp, String reason) {
        if (battleFinishSink != null) {
            battleFinishSink.requestFinish(battleId, winnerCamp, reason);
        } else {
            LOGGER.warn("[BATTLE_FINISH] finish sink not registered: battleId={}, winnerCamp={}, reason={}",
                battleId, winnerCamp, reason);
        }
    }

    /**
     * 启动战斗会话
     */
    public void start() {
        // 对齐线程归属规范：装配期的状态初始化 SHALL 在 owner 线程启动之前完成，
        // 使 Thread.start() 成为唯一发布边；原写法在线程启动之后由装配线程回写这批字段。
        lifecycleCoordinator.onSessionStarted();

        if (!actorRuntime.start(new BattleMessageConsumer(this))) {
            return;
        }

        LOGGER.info("Started battle session: {} ({}) in thread: {}",
            battleId, battleName, Thread.currentThread().getName());
    }

    /**
     * 添加玩家到战斗
     * @param playerId 玩家ID
     * @param playerName 玩家名称
     * @return 是否成功添加
     */
    public boolean addPlayer(long playerId, String playerName) {
        return runAddPlayerSync(playerId, playerName);
    }

    /**
     * 从战斗中移除玩家
     * @param playerId 玩家ID
     * @return 是否成功移除
     */
    public boolean removePlayer(long playerId) {
        return runRemovePlayerSync(playerId);
    }

    /**
     * 提交战斗消息到处理队列
     * @param playerId 玩家ID
     * @param messageId 消息ID
     * @param messageBytes 消息字节数组
     * @return 是否成功提交
     */
    public boolean submitMessage(long playerId, int messageId, byte[] messageBytes) {
        return getCapabilityBundle().submitMessage(playerId, messageId, messageBytes, null);
    }

    /**
     * 开始战斗
     * 对齐 C++ CSSBattle::SetBattleState(eSSBS_Playing)
     */
    public void startBattle() {
        boolean enteringInProgress = this.battleState != BattleState.IN_PROGRESS;
        lifecycleCoordinator.startBattle();

        // 对齐 C++：当会话生命周期进入 IN_PROGRESS 时，更新战斗业务状态
        if (enteringInProgress && lifecycleCoordinator.getBattleState() == SessionLifecycleState.IN_PROGRESS) {
            this.battleState = BattleState.IN_PROGRESS;
            reconnectSnapshotService.initializeRushTiming(System.currentTimeMillis());

            // 对齐 C++ CSSBattle::SetBattleState：循环所有玩家，调用 addUserToSight
            sightRegistrationService.addAllPlayersToSight();
        }
    }

    /** 兼容历史入口：BattleMessageConsumer 经本方法在 owner 线程内处理消息。 */
    void processBattleMessage(NetMessage message) {
        messageGateway.processBattleMessage(message);
    }

    // ==================== AI 机器人（Hero 行为树） ====================

    // Getter 方法
    /**
     * 设置战斗信息（由 BattleSessionRuntimeFactory 在创建时调用）
     */
    void setBattleInfo(BattleInfo battleInfo) {
        runtimeState.setBattleInfo(battleInfo);
    }

    public String getBattleName() {
        return battleName;
    }

    public BattleState getBattleState() {
        return this.battleState;
    }

    /**
     * 对齐 C++ CSSBattle::SetBattleState()：设置战斗业务状态。
     */
    public void setBattleState(BattleState battleState) {
        this.battleState = battleState;
    }

    public BattleMapNpcManager getMapNpcManager() {
        return mapNpcManager;
    }

    public GridNavMap getNavMap() {
        return unitSpaceLookup.getNavMap();
    }

    public void setNavMap(GridNavMap navMap) {
        unitSpaceLookup.setNavMap(navMap);
    }

    // ==================== battle 级位置/碰撞工具（对齐 C++ MoveMgr/ResetPos/GetAroundFreePos/IfPosImpact） ====================

    // ==================== SendMsgToAllWatcher（对齐 C++ CSSBattle::SendMsgToAllWatcher） ====================

    // ==== ForceMove 下行协议（对齐 C++ MoveEffect -> GSToGC NotifySkillModelStartForceMove 系列） ====

    // ==================== 技能效果模型同步（对齐 GSToGC SkillModel* 协议） ====================

    public void notifySkillModelRangeEnd(long guid, int uniqueId) {
        getCapabilityBundle().notifySkillModelRangeEnd(guid, uniqueId, null);
    }

    public long notifySkillModelStartLink(long guid, Position beginPos, long targetGuid, int effectId, int uniqueId) {
        return getCapabilityBundle().notifySkillModelStartLink(guid,
            beginPos,
            targetGuid,
            effectId,
            uniqueId,
            /*useCasterPosAsStartPoint=*/true);
    }

    public void notifyPassitiveSkillRelease(long guid, int passiveSkillId, int timeLeftMillis) {
        notifyGateway.notifyPassitiveSkillRelease(guid, passiveSkillId, timeLeftMillis);
    }

    public void notifyCurCp(long targetGuid, int personCp, int teamCp) {
        notifyGateway.notifyCurCp(targetGuid, personCp, teamCp);
    }

    /** 兼容历史反射入口与测试覆写：仅单行委托到通知承载者，不承载业务逻辑。 */
    public void sendMsgToAllWatcher(Message msg, int msgId) {
        notifyGateway.sendMsgToAllWatcher(msg, msgId);
    }

    /** 注入本场消息路由器；由 BattleSessionRuntimeFactory 从 BattleComponent 装配，转发到承载者。 */
    /** 注入本场心跳阶段推进入口；由 BattleSessionRuntimeFactory 装配。 */
    public void setHeartbeatTickDelegate(LongConsumer heartbeatTickDelegate) {
        this.heartbeatTickDelegate = heartbeatTickDelegate;
    }

    public void setBattleOutbound(BattleOutbound battleOutbound) {
        this.battleOutbound = battleOutbound;
        notifyGateway.setBattleOutbound(battleOutbound);
    }

    public void setBattleUnicastOutbound(BattleUnicastOutbound battleUnicastOutbound) {
        this.battleUnicastOutbound = battleUnicastOutbound;
        notifyGateway.setBattleUnicastOutbound(battleUnicastOutbound);
    }

    public void setPlayerBattleStatsProvider(LongFunction<BattleUserInfo> playerBattleStatsProvider) {
        this.playerBattleStatsProvider = playerBattleStatsProvider != null ? playerBattleStatsProvider
            : new NullPlayerBattleStatsProvider();
        unitEventBridgeService.setPlayerBattleStatsProvider(this.playerBattleStatsProvider);
        heroAssistService.setPlayerBattleStatsProvider(this.playerBattleStatsProvider);
        reconnectSnapshotService.setPlayerBattleStatsProvider(this.playerBattleStatsProvider);
    }

    /**
     * 仅供 battle 内系统层调用，避免把 outbound 下沉到每个 system 的构造参数中。
     */
    public BattleOutbound getBattleOutboundInternal() {
        return battleOutbound;
    }

    /**
     * 仅供 battle 内系统层调用。
     */
    public BattleUnicastOutbound getBattleUnicastOutboundInternal() {
        return battleUnicastOutbound;
    }

    void setCurrentBattleTimeMillis(long currentBattleTimeMillis) {
        runtimeState.setCurrentBattleTimeMillis(Math.max(0L, currentBattleTimeMillis));
    }

    public boolean isAutoAttacking(long playerId) {
        HeroAiState heroAi = heroAiQueryService.resolveHeroAi(playerId);
        return heroAi != null && heroAi.isAutoAttacking();
    }

    // ==================== 战斗世界对象管理（正式开打后） ====================

    /** 对齐 C++ `EAltarBornNpcType`：祭坛 icon 添加。 */
    public static final int ALTAR_ICON_OP_ADD = 0;

    /** 对齐 C++ `EAltarBornNpcType`：祭坛 icon 删除。 */
    public static final int ALTAR_ICON_OP_DEL = 1;

    /** battle 内统一随机源（用于概率触发/暴击/闪避等）。 */
    public void handleGuideStepComp(long playerId, GCToSS.AskSSGuideStepComp msg) {
        BattleInfo info = getCapabilityBundle().getBattleInfo();
        SceneBattleType battleType = info == null ? SceneBattleType.FREE : info.getBattleType();
        if (!getCapabilityBundle().supportsGuideBattleSpecialization()
            || battleType != SceneBattleType.GUIDE1) {
            LOGGER.warn("GuideStepComp rejected: battleId={}, playerId={}, battleType={}, guideSpecialized={}",
                battleId,
                playerId,
                battleType,
                getCapabilityBundle().supportsGuideBattleSpecialization());
            return;
        }
        guideEventService.handleGuideStepComp(playerId, msg);
    }

    void processSpecializedHeartbeat(long nowMillis, long deltaMillis) {
        // 默认 CSSBattle 路径没有仅引导使用的心跳钩子
    }

    void processSpecializedTimeout(long nowMillis) {
        // 默认 CSSBattle 路径没有仅引导使用的超时钩子
    }

    void onBattleFinished() {
        // 默认 CSSBattle 路径没有仅引导使用的结束钩子
    }

    /** owner 线程 100ms 心跳节拍：单行委托到本场心跳阶段推进系统。 */
    void processUnitTick(long nowMillis, long deltaMillis) {
        tickDispatcher.dispatchUnitTick(nowMillis, deltaMillis);
    }

    void processPassiveTick(long nowMillis, int deltaMillis) {
        tickDispatcher.dispatchPassiveTick(nowMillis, deltaMillis);
    }

    void processEffectTick(long nowMillis, int deltaMillis) {
        tickDispatcher.dispatchEffectTick(nowMillis, deltaMillis);
    }

    void processSpawnTick(long nowMillis) {
        tickDispatcher.dispatchSpawnTick(nowMillis);
    }

    void processRushTimingTick(long nowMillis) {
        tickDispatcher.dispatchRushTimingTick(nowMillis);
    }

    void processSightTick(long nowMillis) {
        tickDispatcher.dispatchSightTick(nowMillis);
    }

    void processRobotAiTick(long nowMillis) {
        tickDispatcher.dispatchRobotAiTick(nowMillis);
    }

    BattleLifecycleCoordinator getLifecycleCoordinator() {
        return lifecycleCoordinator;
    }

    /**
     * 兼容历史单测反射入口：仅桥接到 BattleSpawnSystem，不承载业务逻辑。
     */
    @SuppressWarnings("unused")
    private void processCommonWildMonsterBorn(Long nowMillis) {
        if (nowMillis == null) {
            return;
        }
        spawnSystem.processCommonWildMonsterBorn(nowMillis);
    }

    /**
     * 兼容历史单测反射入口：仅桥接到 BattleSpawnSystem，不承载业务逻辑。
     */
    @SuppressWarnings("unused")
    private void processGuideBornSoldier(Long nowMillis) {
        if (nowMillis == null) {
            return;
        }
        spawnSystem.processGuideBornSoldier(nowMillis);
    }

    /**
     * 兼容历史单测反射入口：仅桥接到 BattleSpawnSystem，不承载业务逻辑。
     */
    @SuppressWarnings("unused")
    private void processAltarBornSoldier(Long nowMillis) {
        if (nowMillis == null) {
            return;
        }
        spawnSystem.processAltarBornSoldier(nowMillis);
    }

    public boolean reportAltarStrawSolder(long playerGuid, int altarId, int monsterTypeId) {
        if (playerGuid <= 0 || altarId <= 0 || monsterTypeId <= 0) {
            return false;
        }
        return spawnSystem.reportAltarStrawSolder(playerGuid, altarId, monsterTypeId);
    }

    int getGuideWildMonsterAliveCount(int pointId) {

        return spawnSystem.getGuideWildMonsterAliveCount(pointId);
    }

    long getGuideWildMonsterNextBornTimeMillis(int pointId) {
        return spawnSystem.getGuideWildMonsterNextBornTimeMillis(pointId);
    }

    int getAltarBornAliveCount(int altarId) {
        return spawnSystem.getAltarBornAliveCount(altarId);
    }

    long getAltarBornNextBornTimeMillis(int altarId) {
        return spawnSystem.getAltarBornNextBornTimeMillis(altarId);
    }

    boolean hasAltarBornSoldierState(int altarId) {
        return spawnSystem.hasAltarBornSoldierState(altarId);
    }

    /**
     * battle 内效果管理器（EffectMgr）。
     */
    public BattleEffectManager getEffectManager() {
        return effectManager;
    }

    public PassiveSkillManager getPassiveSkillManager() {
        return passiveSkillManager;
    }

    public BattleGoodsRuleService getGoodsRuleService() {
        return goodsRuleService;
    }

    /** 效果运行时工厂（由 BattleUnitContext 契约暴露）。 */
    /** AI 运行时工厂（由 BattleUnitContext 契约暴露给运行时对象）。 */
    /** 单位运行时工厂（由 BattleUnitContext 契约暴露给运行时对象）。 */
    public UnitRegistry getUnitRegistry() {
        return unitRegistry;
    }

    /**
     * 仅供 battle 内逻辑调用：把效果实例交给 battle 级 EffectMgr 统一调度。
     */
    public void addEffect(SkillEffect effect, long nowMillis) {
        getCapabilityBundle().addEffect(effect, nowMillis, -1);
    }

    /** 兼容历史测试子类覆写入口：效果链展开前的绑定与效果登记由根对象桥接。 */
    public void addEffect(SkillEffect effect, long nowMillis, int triggerDelayOverrideMs) {
        if (effect == null) {
            return;
        }
        effect.bindBattleContext(getCapabilityBundle(), getCapabilityBundle(), getCapabilityBundle(),
            getCapabilityBundle(), getCapabilityBundle());
        getEffectManager().addEffect(effect, nowMillis, triggerDelayOverrideMs);
    }

    /**
     * 对齐 C++ `CSSEffectMgr::AddEffectsFromCfg`：通过 effectId 列表展开并创建效果实例。
     */
    public void addEffectsFromCfg(List<Integer> effectIds, GameUnit caster, List<GameUnit> targets, long nowMillis) {
        addEffectsFromCfg(effectIds, caster, targets, nowMillis, null, null);
    }

    /**
     * 扩展入口：允许上层传入“上一层技能开始对象”（对齐 C++ m_pcStartSkillGU）。
     */
    public void addEffectsFromCfg(List<Integer> effectIds,
        GameUnit caster,
        List<GameUnit> targets,
        long nowMillis,
        GameUnit startSkillUnit) {
        addEffectsFromCfg(effectIds, caster, targets, nowMillis, startSkillUnit, null);
    }

    /**
     * 扩展入口：允许上层传入“源技能上下文”（普攻/技能）。
     * <p>
     * 目的：让链式触发出来的子效果继承正确的 skill 语义，避免被动触发与暴击口径偏离。
     */
    public void addEffectsFromCfg(List<Integer> effectIds,
        GameUnit caster,
        List<GameUnit> targets,
        long nowMillis,
        GameUnit startSkillUnit,
        Skill sourceSkill) {
        addEffectsFromCfg(effectIds, caster, targets, nowMillis, startSkillUnit, sourceSkill, null, null);
    }

    /**
     * 扩展入口：允许链路层显式传入 pos/dir（对齐 C++ AddEffectsFromCfg 的 m_cPos/m_cDir 快照语义）。
     */
    public void addEffectsFromCfg(List<Integer> effectIds,
        GameUnit caster,
        List<GameUnit> targets,
        long nowMillis,
        GameUnit startSkillUnit,
        Skill sourceSkill,
        Position chainPos,
        Vector3 chainDir) {
        if (isAddEffectsFromCfg4ArgsOverridden()) {
            addEffectsFromCfg(effectIds, caster, targets, nowMillis);
            return;
        }
        effectChainFacade.addEffectsFromCfg(effectIds, caster, targets, nowMillis, startSkillUnit, sourceSkill,
            chainPos, chainDir);
    }

    /**
     * 对齐 C++ `CSSEffectMgr::AddEffectsFromCfg`：结构化 nextCfg（支持 delay/dependedArr）。
     */
    public void addEffectsFromNextCfgs(List<NextEffectCfg> nextCfgs,
        GameUnit caster,
        List<GameUnit> targets,
        long nowMillis,
        GameUnit startSkillUnit) {
        addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis, startSkillUnit, null);
    }

    /**
     * 扩展入口：结构化 nextCfg + 源技能上下文透传。
     */
    public void addEffectsFromNextCfgs(List<NextEffectCfg> nextCfgs,
        GameUnit caster,
        List<GameUnit> targets,
        long nowMillis,
        GameUnit startSkillUnit,
        Skill sourceSkill) {
        getCapabilityBundle().addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis, startSkillUnit, sourceSkill,
            null, null);
    }

    public void addEffectsFromNextCfgs(List<NextEffectCfg> nextCfgs,
        GameUnit caster,
        List<GameUnit> targets,
        long nowMillis) {
        addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis, null);
    }

    /**
     * 兼容历史测试/扩展：判断子类是否覆写了 4 参 addEffectsFromCfg。
     *
     * @return 子类覆写时返回 true
     */
    private boolean isAddEffectsFromCfg4ArgsOverridden() {
        Boolean v = overrideAddEffectsFromCfg4Args;
        if (v != null) {
            return v;
        }
        boolean overridden;
        try {
            java.lang.reflect.Method m = getClass().getMethod(
                "addEffectsFromCfg",
                java.util.List.class,
                com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit.class,
                java.util.List.class,
                long.class);
            overridden = m.getDeclaringClass() != BattleSession.class;
        } catch (NoSuchMethodException ignore) {
            overridden = false;
        }
        overrideAddEffectsFromCfg4Args = overridden;
        return overridden;
    }

    public Long getLockedTarget(long playerGuid) {
        GameUnit hero = heroAiQueryService.resolveHeroUnit(playerGuid);
        if (hero == null) {
            return null;
        }
        // 对齐 C++ GetLockedTargetGUID() < 1 表示未锁定：对外仍以 null 表达，保持既有调用点判定不变
        long locked = hero.getLockedTargetObjGuid();
        return locked > 0 ? locked : null;
    }

    public int getMaxPlayers() {
        return maxPlayers;
    }

    Boolean runAddPlayerSync(long playerId, String playerName) {
        return playerMembershipService.addPlayer(battleId,
            lifecycleCoordinator.getBattleState(), playerId, playerName);
    }

    Boolean runRemovePlayerSync(long playerId) {
        return playerMembershipService.removePlayer(battleId, playerId);
    }

    // ===== 配置查询 getter（委托给 BattleConfigLookup，对齐聚合契约 BattleConfigLookup） =====

    /** 暴露可替换的配置承载者（测试注入与装配期覆盖用）。 */
    public BattleConfigLookupImpl configLookup() {
        return configLookup;
    }

    /** 暴露notify承载者（B2 通知壳迁移后由调用方直接使用）。 */
    public BattleNotifyService notifyService() {
        return notifyService;
    }
    /** B4 暴露 playerMembershipService 供调用方直接使用（委托壳已迁出）。 */
    public BattlePlayerMembershipService playerMembershipService() {
        return playerMembershipService;
    }

    /** B4 暴露 spaceService 供调用方直接使用（委托壳已迁出）。 */
    public BattleSpaceService spaceService() {
        return spaceService;
    }

    /** B4 暴露 hurtRuleService 供调用方直接使用（委托壳已迁出）。 */
    public BattleHurtRuleService hurtRuleService() {
        return hurtRuleService;
    }

    /** B4 暴露 runtimeContext 供调用方直接使用（委托壳已迁出）。 */
    public BattleRuntimeContext runtimeContext() {
        return runtimeContext;
    }

    /** B4 暴露 runtimeState 供调用方直接使用（getCreateTime 委托壳已迁出）。 */
    public BattleRuntimeState runtimeState() {
        return runtimeState;
    }

    public BattleActorRuntime actorRuntime() {
        return actorRuntime;
    }
    /** B5 暴露英雄 AI 查询服务（AI 查询链已迁出）。 */
    public BattleHeroAiQueryService heroAiQueryService() {
        return heroAiQueryService;
    }

    /** 暴露视野注册服务（视野注册业务方法已迁出）。 */
    public BattleSightRegistrationService sightRegistrationService() {
        return sightRegistrationService;
    }
    /** 暴露英雄助攻服务（addHeroAssist 实现体已迁出）。 */
    public BattleHeroAssistService heroAssistService() {
        return heroAssistService;
    }
    /** 装配 getter：供能力域承载者延迟解引用（A1 白名单装配职责）。 */
    public BattleActorRuntime getActorRuntime() {
        return actorRuntime;
    }

    /** 装配 getter：供能力域承载者延迟解引用（A1 白名单装配职责）。 */
    public BattleConfigLookupImpl getConfigLookup() {
        return configLookup;
    }

    /** 装配 getter：供能力域承载者延迟解引用（A1 白名单装配职责）。 */
    public BattleEffectChainFacade getEffectChainFacade() {
        return effectChainFacade;
    }

    /** 装配 getter：供能力域承载者延迟解引用（A1 白名单装配职责）。 */
    public BattleHeroAssistService getHeroAssistService() {
        return heroAssistService;
    }

    /** 装配 getter：供能力域承载者延迟解引用（A1 白名单装配职责）。 */
    public BattleHurtRuleService getHurtRuleService() {
        return hurtRuleService;
    }

    /** 装配 getter：供能力域承载者延迟解引用（A1 白名单装配职责）。 */
    public BattleLookupGatewayImpl getLookupGateway() {
        return lookupGateway;
    }

    /** 装配 getter：供能力域承载者延迟解引用（A1 白名单装配职责）。 */
    public BattleMessageGatewayImpl getMessageGateway() {
        return messageGateway;
    }

    /** 装配 getter：供能力域承载者延迟解引用（A1 白名单装配职责）。 */
    public BattleNotifyGatewayImpl getNotifyGateway() {
        return notifyGateway;
    }

    /** 装配 getter：供能力域承载者延迟解引用（A1 白名单装配职责）。 */
    public BattlePartialCapabilityGatewayImpl getPartialGateway() {
        return partialGateway;
    }

    /** 装配 getter：供能力域承载者延迟解引用（A1 白名单装配职责）。 */
    public BattleReconnectSnapshotService getReconnectSnapshotService() {
        return reconnectSnapshotService;
    }

    /** 装配 getter：供能力域承载者延迟解引用（A1 白名单装配职责）。 */
    public BattleRuntimeContext getRuntimeContext() {
        return runtimeContext;
    }

    /** 装配 getter：供能力域承载者延迟解引用（A1 白名单装配职责）。 */
    public BattleSpaceService getSpaceService() {
        return spaceService;
    }

    /** 装配 getter：供能力域承载者延迟解引用（A1 白名单装配职责）。 */
    public BattleSpawnSystem getSpawnSystem() {
        return spawnSystem;
    }

    /** 装配 getter：供能力域承载者延迟解引用（A1 白名单装配职责）。 */
    public BattleUnitCapabilityGatewayImpl getUnitCapabilityGateway() {
        return unitCapabilityGateway;
    }

    /** 装配 getter：供战斗命令入口承载者延迟解引用。 */
    public BattleHeroAiQueryService getHeroAiQueryService() {
        return heroAiQueryService;
    }

    public BattleNotifyService getNotifyService() {
        return notifyService;
    }

    public BattleWorldLifecycleService getWorldLifecycleService() {
        return worldLifecycleService;
    }

    public BattlePlayerMembershipService getPlayerMembershipService() {
        return playerMembershipService;
    }

    public BattleSightRegistrationService getSightRegistrationService() {
        return sightRegistrationService;
    }

    public SightSystem getSightSystem() {
        return sightSystem;
    }

    public RobotSkillMemory getRobotSkillMemory() {
        return robotSkillMemory;
    }

    public BattleCommandAccessImpl getCommandAccess() {
        return commandAccess;
    }

    /**
     * 停止战斗会话。
     * <p>
     * 强 A 形态：停止请求也应通过 battle 线程收口；外部线程负责发起请求并等待线程退出。
     */
    public void stop() {
        actorRuntime.stop(new StopInBattleThreadCommand(lifecycleCoordinator));
        LOGGER.info("Stopped battle session: {} ({})", battleId, battleName);
    }
    /**
     * 提交战斗内命令（用于 battle 外线程的写入操作）。
     */
    /** 跨线程入队入口：battle 外线程投递命令，由 owner 线程消费执行。 */
    public boolean offerCommand(BattleCommand cmd) {
        return threadContext.offerCommand(cmd);
    }
    public void processHeartbeatTick(long nowMillis) {
        heartbeatTickDelegate.accept(nowMillis);
    }
    public long getRandomSeed() {
        return runtimeContext.getRandomSeed();
    }
    public int getQueueSize() {
        return actorRuntime.getQueueSize();
    }
    public Thread getProcessingThread() {
        return actorRuntime.getProcessingThread();
    }

    public void setMapId(Integer mapId) {
        runtimeState.setMapId(mapId);
    }
    public void setBattleMessageRouter(BattleMessageRouter battleMessageRouter) {
        messageGateway.setBattleMessageRouter(battleMessageRouter);
    }
    /**
     * 兵线小兵出兵初始化：薄转发到 BattleSpawnSystem（对齐 C++ `InitBattleParamCfg()` 里
     * `m_SolderSev->SetNPCNextBornCDMisec(eDelay_Solder)` 那一段）。
     */
    public void initSolderBorn(int mapId) {
        spawnSystem.initSolderBorn(mapId);
    }
    /**
     * 设置 battle 随机种子（测试/调试用）。
     * <p>
     * 注意：应在 battle start 之前调用以避免“半程换 seed”导致随机序列突变。
     */
    public void setRandomSeed(long seed) {

        runtimeContext.setRandomSeed(seed);
    }

    public void notifySkillModelEmit(long guid,
        int effectId,
        int uniqueId,
        Vector3 dir,
        long targetGuid,
        Position targetPos,
        boolean ifAbsorbSkill) {
        notifyService.notifySkillModelEmit(guid, effectId, uniqueId, dir, targetGuid, targetPos, ifAbsorbSkill);
    }
    /**
     * 暂停战斗
     */
    public void pauseBattle() {
        lifecycleCoordinator.pauseBattle();
    }
    public PlayerRegistry getPlayerRegistry() {
        return playerRuntimeService.getPlayerRegistry();
    }
    public Position getLastFreePosByPath(Position start,
        Position end,
        long ignoreObjGuid,
        boolean checkStatic,
        boolean checkDynamic) {
        return spaceService.getLastFreePosByPath(start, end, ignoreObjGuid, checkStatic, checkDynamic);
    }
    public void allowGuideBuildingBeHurt(long buildingObjGuid) {
        hurtRuleService.allowGuideBuildingBeHurt(buildingObjGuid);
    }
    /**
     * SPECIAL sightKey 分组的 Range 路由入口（非 CAMP/OB）。
     */
    public long notifySkillModelRangeInSpecialSight(int specialGroup,
        long guid,
        int effectId,
        int uniqueId,
        Vector3 dir,
        Position pos) {
        return notifyService.notifySkillModelRangeInSpecialSight(specialGroup, guid, effectId, uniqueId, dir, pos);
    }
    /**
     * 按指定锚点对象路由 Leading 广播。
     * <p>
     * - `anchorGuid`：决定可见 watcher 的 AOI 锚点（可为 Range/SPECIAL 容器对象）
     * - `guid`：写入协议体的 guid 字段（对齐客户端表现锚点）
     */
    public void notifySkillModelLeadingByAnchor(long anchorGuid,
        long guid,
        int effectId,
        int uniqueId,
        long targetGuid,
        int state) {
        notifyService.notifySkillModelLeadingByAnchor(anchorGuid, guid, effectId, uniqueId, targetGuid, state);
    }
    public boolean isRunning() {
        return actorRuntime.isRunning();
    }
    public boolean ifPosImpact(double worldX, double worldZ, long ignoreObjGuid, boolean checkStatic,
        boolean checkDynamic) {
        return spaceService.ifPosImpact(worldX, worldZ, ignoreObjGuid, checkStatic, checkDynamic);
    }
    /**
     * 恢复战斗
     */
    public void resumeBattle() {
        lifecycleCoordinator.resumeBattle();
    }
    /**
     * 设置受击合法性检查器。
     * <p>
     * 用于对齐 C++ `CSSBattle::CheckObjCanBeHurt` 的可定制规则（例如新手引导限制建筑可受击阶段）。
     */
    public void setObjCanBeHurtChecker(BiPredicate<GameUnit, GameUnit> checker) {
        hurtRuleService.setObjCanBeHurtChecker(checker);
    }

    public boolean submitMessage(long playerId, int messageId, byte[] messageBytes, ChannelHandlerContext ctx) {
        return messageGateway.submitMessage(playerId, messageId, messageBytes, ctx);
    }
    public void notifySkillModelRange(long guid, int effectId, int uniqueId, Vector3 dir, Position pos) {
        notifyGateway.notifySkillModelRange(guid, effectId, uniqueId, dir, pos);
    }
    public void notifySkillModelRangeEnd(long guid, int uniqueId, Position pos) {
        notifyGateway.notifySkillModelRangeEnd(guid, uniqueId, pos);
    }
    public void notifySkillInfoChanged(long heroObjGuid) {
        notifyGateway.notifySkillInfoChanged(heroObjGuid);
    }
    /**
     * 扩展入口：结构化 nextCfg + 源技能上下文 + pos/dir 快照透传。
     */
    public void addEffectsFromNextCfgs(List<NextEffectCfg> nextCfgs,
        GameUnit caster,
        List<GameUnit> targets,
        long nowMillis,
        GameUnit startSkillUnit,
        Skill sourceSkill,
        Position chainPos,
        Vector3 chainDir) {
        effectChainFacade.addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis, startSkillUnit, sourceSkill,
            chainPos, chainDir);
    }
}
