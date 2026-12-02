package com.gzc.just.play.last.war.sceneserver.battle.manager;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.LongConsumer;
import java.util.function.LongFunction;

import com.google.protobuf.Message;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.ai.HeroAiState;
import com.gzc.just.play.last.war.sceneserver.ai.HeroAiStateUtils;
import com.gzc.just.play.last.war.sceneserver.ai.HeroRobotAiState;
import com.gzc.just.play.last.war.sceneserver.ai.factory.BattleAiFactory;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSkillMemory;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeType;
import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleUnitCombatService;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleAssembler;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleSeed;
import com.gzc.just.play.last.war.sceneserver.battle.effect.BattleEffectChainFacade;
import com.gzc.just.play.last.war.sceneserver.battle.effect.BattleEffectChainService;
import com.gzc.just.play.last.war.sceneserver.battle.effect.BattleEffectManager;
import com.gzc.just.play.last.war.sceneserver.battle.finish.BattleFinishRulesService;
import com.gzc.just.play.last.war.sceneserver.battle.finish.BattleFinishSink;
import com.gzc.just.play.last.war.sceneserver.battle.goods.BattleGoodsRuleUtils;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattlePlayer;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleRuntimeState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.move.BattleMovementAppUtils;
import com.gzc.just.play.last.war.sceneserver.battle.move.BattleUnitMovementService;
import com.gzc.just.play.last.war.sceneserver.battle.move.MoveRejectStateSyncService;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageRouter;
import com.gzc.just.play.last.war.sceneserver.battle.recovery.BattleRecoveryAppUtils;
import com.gzc.just.play.last.war.sceneserver.battle.space.BattleSpaceService;
import com.gzc.just.play.last.war.sceneserver.battle.system.ActionStateSyncSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleEffectTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleGuideEventService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleHurtRuleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleNotifyService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattlePassiveTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleRobotAiTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSightTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSpawnSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitBehaviorService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitEventBridgeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.GuideBattleEventRule;
import com.gzc.just.play.last.war.sceneserver.battle.system.MovementSyncSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.RobotAiSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillStateSyncSystem;
import com.gzc.just.play.last.war.sceneserver.battle.util.BattleThreadGateHelper;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleContextView;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleGuideAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleLifecycleAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleLookupGatewayImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMessageGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMessageGatewayImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGatewayImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleOutboundGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePartialCapabilityGatewayImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerIntentLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerMembershipService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerRuntimeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleRobotSkillMemoryAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitCapabilityGatewayImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleWorldLifecycleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.HeroRuntime;
import com.gzc.just.play.last.war.sceneserver.battle.world.PlayerRegistry;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;
import com.gzc.just.play.last.war.sceneserver.config.AltarBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.CommonWildMonsterConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideHurtBuildConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapBaseConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapObjConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.NextEffectCfg;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.effect.StatusEffectManager;
import com.gzc.just.play.last.war.sceneserver.effect.factory.BattleEffectFactory;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.factory.BattleUnitFactory;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitListener;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitUtils;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.MoveHolder;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NpcAiKind;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMapFactory;
import com.gzc.just.play.last.war.sceneserver.move.astar.WorldPoint;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillManager;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.SightMsgType;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;
import com.gzc.just.play.last.war.sceneserver.skill.SkillManager;

/**
 * 战斗会话类，封装一个战斗的游戏逻辑处理
 * 每个战斗会话对应一个虚拟线程
 */
public class BattleSession implements BattleUnitLookup, BattlePlayerLookup,
    BattleOutboundGateway, BattleContextView,
    BattleConfigLookup, BattleNotifyGateway, BattleUnitSpaceLookup, BattlePlayerIntentLookup,
    BattleEffectChainAccess, BattleIdentityAccess, BattleMessageGateway, BattleGuideAccess,
    BattleLifecycleAccess, BattleRobotSkillMemoryAccess {

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleSession.class);

    private static final GridNavMap DEFAULT_NAV_MAP = new GridNavMapFactory().createDefaultBattleMap();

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

    /** battle 使用的导航网格（按 mapId 绑定）。 */
    private GridNavMap navMap;

    /** battle 运行时上下文：统一承接随机源与战斗内序列生成。 */
    private BattleRuntimeContext runtimeContext;

    /** 玩家运行态 / 英雄运行态服务。 */
    private BattlePlayerRuntimeService playerRuntimeService;

    /** 进程级单例：技能配置（SkillConfigManager）。声明在 unitRegistry 之前，供装配期注入。 */
    private SkillConfigManager skillConfig;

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

    /** 进程级单例：单位/英雄配置（UnitConfigManager）。声明在 passiveSkillManager 之前。 */
    private UnitConfigManager unitConfig;

    /** 战斗结束规则判定（per-battle 实例，由 factory 每场 new 后注入）。 */
    private BattleFinishRulesService finishRules;

    /** 移动拒绝状态回显（per-battle 实例，由 factory 每场 new 后注入）。 */
    private MoveRejectStateSyncService moveRejectStateSyncService;

    /** 移动入口编排（per-battle 实例，由 factory 每场 new 后注入）。 */
    private BattleMovementAppUtils movementAppService;

    /** 战斗结束出口（由 BattleService 注册）。 */
    private BattleFinishSink battleFinishSink;

    /**
     * 进程级单例：Robot AI 配置。声明在 passiveSkillManager 之前，
     * 保证 PassiveSkillManager 构造时就能拿到（字段按声明顺序初始化）。
     */
    private RobotAiConfigManager robotAiConfig;

    /** 进程级单例：被动技能配置。 */
    private PassiveSkillConfigManager passiveSkillConfig;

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

    /** 对齐 C++ `eDelay_Solder/BatmanDelay`：正式开打后的冲线解锁延时。 */
    private long battleRushDelayMillis;

    /** 对齐 C++ `GetBattleStateStartTime()`：正式开打时间。 */
    private long battleInProgressStartTimeMillis;

    /** 对齐 C++ `m_bIsCanRushNpc`：是否已解锁冲线/出兵。 */
    private boolean battleRushNpcUnlocked;

    /** 对齐 C++ `m_BattleRushNpcTime`：解锁瞬间固化给客户端的时间戳。 */
    private long battleRushNpcTimeMillis;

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
    private BattleGoodsRuleUtils goodsRuleService;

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

    /**
     * 进程级单例（Guide 建筑可受击配置）：由 BattleSessionRuntimeFactory 注入进程级实例。
     *
     * 缺省值是 new，只用于单测直接 new BattleSession 的场景；
     * 正式装配一定是 factory 通过 setGuideHurtBuildConfig 覆盖进来的那一份。
     */
    private GuideHurtBuildConfigManager guideHurtBuildConfig;

    /** 进程级单例：地图静态 NPC 配置（MapObjCfg）。 */
    private MapObjConfigManager mapObjConfig;

    /** 进程级单例：祭坛出兵配置。 */
    private AltarBornNpcConfigManager altarBornNpcConfig;

    /** 进程级单例：通用野怪配置。 */
    private CommonWildMonsterConfigManager commonWildMonsterConfig;

    /** 进程级单例：Guide 出兵配置。 */
    private GuideBornNpcConfigManager guideBornNpcConfig;

    /** 进程级单例：基地/兵线出兵配置（MapBaseConfig）。 */
    private MapBaseConfigManager mapBaseConfig;

    /** 引导事件服务：承接 guide step -> rule/spawn 的事件编排。 */
    private BattleGuideEventService guideEventService;

    /** 效果链展开服务。 */
    private BattleEffectChainService effectChainService;

    /** 效果链 facade：收敛线程门禁与递归深度控制。 */
    private BattleEffectChainFacade effectChainFacade;

    /** 兼容：缓存子类是否覆写了 4 参 addEffectsFromCfg。 */
    private Boolean overrideAddEffectsFromCfg4Args;

    /** 线程门禁统一模板：收口 shouldEnqueue+submitCommand 的重复样板。 */
    private BattleThreadGateHelper gateHelper;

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
        this.skillConfig = assembler.skillConfig;
        this.unitConfig = assembler.unitConfig;
        this.robotAiConfig = assembler.robotAiConfig;
        this.passiveSkillConfig = assembler.passiveSkillConfig;
        this.guideHurtBuildConfig = assembler.guideHurtBuildConfig;
        this.mapObjConfig = assembler.mapObjConfig;
        this.altarBornNpcConfig = assembler.altarBornNpcConfig;
        this.commonWildMonsterConfig = assembler.commonWildMonsterConfig;
        this.guideBornNpcConfig = assembler.guideBornNpcConfig;
        this.mapBaseConfig = assembler.mapBaseConfig;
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
        this.hurtRuleService = assembler.hurtRuleService;
        this.unitEventBridgeService = assembler.unitEventBridgeService;
        this.guideEventService = assembler.guideEventService;
        this.effectChainService = assembler.effectChainService;
        this.mapNpcManager = assembler.mapNpcManager;
        this.tickDispatcher = assembler.tickDispatcher;
        this.actorRuntime = assembler.actorRuntime;
        this.effectChainFacade = assembler.effectChainFacade;
        this.lifecycleCoordinator = assembler.lifecycleCoordinator;
        threadContext.bindCommandExecutor(new DirectCommandExecutor(this));
        gateHelper = new BattleThreadGateHelper(threadContext,
            new EnqueueWritePredicate(this), new EnqueueWriteWithResultFunction(this));
    }

    public GuideHurtBuildConfigManager getGuideHurtBuildConfig() {
        return guideHurtBuildConfig;
    }

    /**
     * 注入容器里的进程级单例（由 BattleSessionRuntimeFactory 调用）。
     */
    public void setGuideHurtBuildConfig(GuideHurtBuildConfigManager guideHurtBuildConfig) {
        if (guideHurtBuildConfig != null) {
            this.guideHurtBuildConfig = guideHurtBuildConfig;
        }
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
        }
    }

    /**
     * 移动拒绝状态回显服务（per-battle 实例）。
     *
     * @return 本场的回显服务；未装配时为 null
     */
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
    public BattleMovementAppUtils getMovementAppService() {
        return movementAppService;
    }

    public void setMovementAppService(BattleMovementAppUtils movementAppService) {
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

    public UnitConfigManager getUnitConfig() {
        return unitConfig;
    }

    public void setUnitConfig(UnitConfigManager unitConfig) {
        if (unitConfig != null) {
            this.unitConfig = unitConfig;
        }
    }

    public SkillConfigManager getSkillConfig() {
        return skillConfig;
    }

    public void setSkillConfig(SkillConfigManager skillConfig) {
        if (skillConfig != null) {
            this.skillConfig = skillConfig;
        }
    }

    public RobotAiConfigManager getRobotAiConfig() {
        return robotAiConfig;
    }

    @Override
    public RobotSkillMemory robotSkillMemoryStore() {
        return lookupGateway.robotSkillMemoryStore();
    }

    public void setRobotAiConfig(RobotAiConfigManager robotAiConfig) {
        if (robotAiConfig != null) {
            this.robotAiConfig = robotAiConfig;
        }
    }

    public PassiveSkillConfigManager getPassiveSkillConfig() {
        return passiveSkillConfig;
    }

    public void setPassiveSkillConfig(PassiveSkillConfigManager passiveSkillConfig) {
        if (passiveSkillConfig != null) {
            this.passiveSkillConfig = passiveSkillConfig;
        }
    }

    public MapObjConfigManager getMapObjConfig() {
        return mapObjConfig;
    }

    public void setMapObjConfig(MapObjConfigManager mapObjConfig) {
        if (mapObjConfig != null) {
            this.mapObjConfig = mapObjConfig;
        }
    }

    public AltarBornNpcConfigManager getAltarBornNpcConfig() {
        return altarBornNpcConfig;
    }

    public void setAltarBornNpcConfig(AltarBornNpcConfigManager altarBornNpcConfig) {
        if (altarBornNpcConfig != null) {
            this.altarBornNpcConfig = altarBornNpcConfig;
        }
    }

    public CommonWildMonsterConfigManager getCommonWildMonsterConfig() {
        return commonWildMonsterConfig;
    }

    public void setCommonWildMonsterConfig(CommonWildMonsterConfigManager commonWildMonsterConfig) {
        if (commonWildMonsterConfig != null) {
            this.commonWildMonsterConfig = commonWildMonsterConfig;
        }
    }

    public GuideBornNpcConfigManager getGuideBornNpcConfig() {
        return guideBornNpcConfig;
    }

    public void setGuideBornNpcConfig(GuideBornNpcConfigManager guideBornNpcConfig) {
        if (guideBornNpcConfig != null) {
            this.guideBornNpcConfig = guideBornNpcConfig;
        }
    }

    public MapBaseConfigManager getMapBaseConfig() {
        return mapBaseConfig;
    }

    public void setMapBaseConfig(MapBaseConfigManager mapBaseConfig) {
        if (mapBaseConfig != null) {
            this.mapBaseConfig = mapBaseConfig;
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
     * 停止战斗会话。
     * <p>
     * 强 A 形态：停止请求也应通过 battle 线程收口；外部线程负责发起请求并等待线程退出。
     */
    public void stop() {
        actorRuntime.stop(new StopInBattleThreadCommand(lifecycleCoordinator));
        LOGGER.info("Stopped battle session: {} ({})", battleId, battleName);
    }

    /**
     * 添加玩家到战斗
     * @param playerId 玩家ID
     * @param playerName 玩家名称
     * @return 是否成功添加
     */
    public boolean addPlayer(long playerId, String playerName) {
        Boolean async = gateHelper.guardBoolean(playerId <= 0,
            new AddPlayerCommand(playerId, playerName),
            new AddPlayerSyncSupplier(this, playerId, playerName));
        if (async != null) {
            return async;
        }
        return playerMembershipService.addPlayer(battleId, lifecycleCoordinator.getBattleState(), playerId, playerName);
    }

    /**
     * 从战斗中移除玩家
     * @param playerId 玩家ID
     * @return 是否成功移除
     */
    public boolean removePlayer(long playerId) {
        Boolean async = gateHelper.guardBoolean(playerId <= 0,
            new RemovePlayerCommand(playerId),
            new RemovePlayerSyncSupplier(this, playerId));
        if (async != null) {
            return async;
        }
        return playerMembershipService.removePlayer(battleId, playerId);
    }

    /**
     * 提交战斗消息到处理队列
     * @param playerId 玩家ID
     * @param messageId 消息ID
     * @param messageBytes 消息字节数组
     * @return 是否成功提交
     */
    public boolean submitMessage(long playerId, int messageId, byte[] messageBytes) {
        return submitMessage(playerId, messageId, messageBytes, null);
    }

    public boolean submitMessage(long playerId, int messageId, byte[] messageBytes, ChannelHandlerContext ctx) {
        return messageGateway.submitMessage(playerId, messageId, messageBytes, ctx);
    }

    /**
     * 提交战斗内命令（用于 battle 外线程的写入操作）。
     */
    public boolean submitCommand(BattleCommand cmd) {
        return threadContext.submitCommand(cmd);
    }

    /**
     * 方案A：当 battle 已启动且当前线程不是 battle 虚拟线程时，写操作应入队到 battle 线程执行。
     */
    private boolean shouldEnqueueToBattleThread() {
        return threadContext.shouldEnqueueToBattleThread();
    }

    /**
     * 统一写入门禁：当调用方位于 battle 外线程时，投递命令并直接返回。
     *
     * @return true 表示已走“异步投递路径”（无论队列是否接受）；false 表示可继续当前线程内执行。
     */
    boolean enqueueWriteIfNeeded(BattleCommand command) {
        if (!shouldEnqueueToBattleThread()) {
            return false;
        }
        if (!submitCommand(command) && LOGGER.isWarnEnabled()) {
            LOGGER.warn("battle command rejected while enqueueing write: battleId={}", battleId);
        }
        return true;
    }

    /**
     * 统一写入门禁（带提交结果）：
     * - 返回 null：当前线程可继续同步执行；
     * - 返回 true/false：表示已走异步投递路径，且值即 submitCommand 结果。
     */
    Boolean enqueueWriteIfNeededWithResult(BattleCommand command) {
        if (!shouldEnqueueToBattleThread()) {
            return null;
        }
        return submitCommand(command);
    }

    /**
     * 开始战斗
     * 对齐 C++ CSSBattle::SetBattleState(eSSBS_Playing)
     */
    public void startBattle() {
        if (gateHelper.runVoid(new StartBattleCommand())) {
            return;
        }

        boolean enteringInProgress = this.battleState != BattleState.IN_PROGRESS;
        lifecycleCoordinator.startBattle();

        // 对齐 C++：当会话生命周期进入 IN_PROGRESS 时，更新战斗业务状态
        if (enteringInProgress && lifecycleCoordinator.getBattleState() == SessionLifecycleState.IN_PROGRESS) {
            this.battleState = BattleState.IN_PROGRESS;
            battleInProgressStartTimeMillis = System.currentTimeMillis();
            battleRushNpcUnlocked = battleRushDelayMillis <= 0;
            battleRushNpcTimeMillis = battleRushNpcUnlocked ? battleInProgressStartTimeMillis : 0L;

            // 对齐 C++ CSSBattle::SetBattleState：循环所有玩家，调用 addUserToSight
            addAllPlayersToSight();
        }
    }

    /**
     * 对齐 C++ CSSBattle::SetBattleState 中的调用逻辑：
     * 循环所有玩家，调用 addUserToSight(playerGuid, camp, false)。
     */
    public void addAllPlayersToSight() {
        var playerToHeroObjGuidMap = playerRuntimeService.getPlayerRegistry().getPlayerToHeroObjGuidMap();
        for (Long playerGuid : playerToHeroObjGuidMap.keySet()) {
            if (playerGuid == null || playerGuid <= 0) {
                continue;
            }

            // 获取玩家阵营
            Long heroObjGuid = playerToHeroObjGuidMap.get(playerGuid);
            if (heroObjGuid == null || heroObjGuid <= 0) {
                continue;
            }

            GameUnit unit = unitRegistry.getUnit(heroObjGuid);
            if (unit == null) {
                continue;
            }

            GameObjectCamp camp = unit.getCamp();
            if (camp == null) {
                continue;
            }

            // 调用 addUserToSight（非 OB 观众，ifOBSight=false）
            sightSystem.addUserToSight(playerGuid, camp, false);
        }
    }

    /**
     * 对齐 C++ CSSBattle::UserReconnectToBattleSS：
     * 玩家重连时，调用 addUserToSight(piUser, pHero->GetCampID())。
     */
    public void addUserToSightForReconnect(long playerGuid) {
        if (playerGuid <= 0) {
            return;
        }

        // 获取玩家阵营
        Long heroObjGuid = getPlayerHeroObjGuid(playerGuid);
        if (heroObjGuid == null || heroObjGuid <= 0) {
            return;
        }

        GameUnit unit = getUnit(heroObjGuid);
        if (unit == null) {
            return;
        }

        GameObjectCamp camp = unit.getCamp();
        if (camp == null) {
            return;
        }

        // 调用 addUserToSight（非 OB 观众，ifOBSight=false）
        sightSystem.addUserToSight(playerGuid, camp, false);
    }

    /**
     * 暂停战斗
     */
    public void pauseBattle() {
        lifecycleCoordinator.pauseBattle();
    }

    /**
     * 恢复战斗
     */
    public void resumeBattle() {
        lifecycleCoordinator.resumeBattle();
    }

    /** 兼容历史入口：BattleMessageConsumer 经本方法在 owner 线程内处理消息。 */
    void processBattleMessage(NetMessage message) {
        messageGateway.processBattleMessage(message);
    }

    // ==================== AI 机器人（Hero 行为树） ====================

    public void setPlayerIsAi(long playerGuid, boolean isAi) {
        if (gateHelper.guardVoid(playerGuid <= 0, new SetPlayerIsAiCommand(playerGuid, isAi))) {
            return;
        }

        playerMembershipService.setPlayerIsAi(playerGuid, isAi);
    }

    public boolean isPlayerAi(long playerGuid) {
        return playerMembershipService.isPlayerAi(playerGuid);
    }

    // Getter 方法
    public long getBattleId() {
        return lookupGateway.getBattleId();
    }

    /**
     * 获取战斗信息（对齐 C++ CSSBattle 的战斗元数据）
     */
    public BattleInfo getBattleInfo() {
        return lookupGateway.getBattleInfo();
    }

    /**
     * 设置战斗信息（由 BattleSessionRuntimeFactory 在创建时调用）
     */
    void setBattleInfo(BattleInfo battleInfo) {
        runtimeState.setBattleInfo(battleInfo);
    }

    /**
     * 是否具备引导战斗特化能力。
     * <p>
     * 普通 BattleSession 对齐 C++ CSSBattle，默认不承接 CSSGuideBattle 专用逻辑。
     */
    public boolean supportsGuideBattleSpecialization() {
        return false;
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
        if (gateHelper.runVoid(new SetBattleStateCommand(battleState))) {
            return;
        }
        this.battleState = battleState;
    }

    public Integer getMapId() {
        return lookupGateway.getMapId();
    }

    public BattleMapNpcManager getMapNpcManager() {
        return mapNpcManager;
    }

    public BattleNotifyService getNotifyService() {
        return notifyGateway.getNotifyService();
    }

    public void setMapId(Integer mapId) {
        runtimeState.setMapId(mapId);
    }

    public GridNavMap getNavMap() {
        return navMap != null ? navMap : DEFAULT_NAV_MAP;
    }

    public void setNavMap(GridNavMap navMap) {
        this.navMap = navMap;
    }

    // ==================== battle 级位置/碰撞工具（对齐 C++ MoveMgr/ResetPos/GetAroundFreePos/IfPosImpact） ====================

    public boolean isStaticBlockedAt(double worldX, double worldZ) {
        return spaceService.isStaticBlockedAt(worldX, worldZ);
    }

    public boolean isDynamicBlockedAt(double worldX, double worldZ, long ignoreObjGuid) {
        return spaceService.isDynamicBlockedAt(worldX, worldZ, ignoreObjGuid);
    }

    public boolean ifPosImpact(double worldX, double worldZ, long ignoreObjGuid, boolean checkStatic,
        boolean checkDynamic) {
        return spaceService.ifPosImpact(worldX, worldZ, ignoreObjGuid, checkStatic, checkDynamic);
    }

    public Position resetPos(Position desired,
        long ignoreObjGuid,
        boolean checkStatic,
        boolean checkDynamic,
        int maxRadiusCells) {
        return partialGateway.resetPos(desired, ignoreObjGuid, checkStatic, checkDynamic, maxRadiusCells);
    }

    public Position resetPos(Position desired, long ignoreObjGuid, boolean checkStatic, boolean checkDynamic) {
        return partialGateway.resetPos(desired, ignoreObjGuid, checkStatic, checkDynamic);
    }

    public double[] resetPosByPath(long moverObjGuid,
        double startX,
        double startZ,
        double endX,
        double endZ,
        boolean checkStatic,
        boolean checkDynamic) {
        return partialGateway.resetPosByPath(moverObjGuid, startX, startZ, endX, endZ, checkStatic, checkDynamic);
    }

    public Position getLastFreePosByPath(Position start,
        Position end,
        long ignoreObjGuid,
        boolean checkStatic,
        boolean checkDynamic) {
        return spaceService.getLastFreePosByPath(start, end, ignoreObjGuid, checkStatic, checkDynamic);
    }

    public Position getFirstFreePosByPath(Position start,
        Position end,
        long ignoreObjGuid,
        boolean checkStatic,
        boolean checkDynamic) {
        return partialGateway.getFirstFreePosByPath(start, end, ignoreObjGuid, checkStatic, checkDynamic);
    }

    public Position getAroundFreePos(Position desired, long ignoreObjGuid, int maxRadiusCells, boolean checkDynamic) {
        return spaceService.getAroundFreePos(desired, ignoreObjGuid, maxRadiusCells, checkDynamic);
    }

    // ==================== SendMsgToAllWatcher（对齐 C++ CSSBattle::SendMsgToAllWatcher） ====================

    /**
     * 对齐 C++ {@code SendMsgToAllWatcher(sMsg, n32MsgID, pGU)}：
     * 向能看见指定对象的 watcher 发送消息。
     * <p>
     * C++ 底层：{@code GetWatcher(pGU, watcherArray, length)} → 逐个 {@code PostMsgToGCLIULU}。
     * Java 底层：委托给 {@link SightSystem#sendMsgToAllWatcher(long, Message, int)}。
     *
     * @param objGuid 对象的 GUID（能看见该对象的 watcher 才会收到消息）
     * @param msg     要发送的消息
     * @param msgId   消息 ID（protobuf MsgID 的 int 值）
     */
    public void sendMsgToAllWatcher(long objGuid, Message msg, int msgId) {
        notifyGateway.sendMsgToAllWatcher(objGuid, msg, msgId);
    }

    /**
     * 对齐 C++ {@code SendMsgToAllWatcher(sMsg, n32MsgID)}：
     * 向战斗中所有 watcher 广播消息。
     * <p>
     * C++ 底层：{@code GetAllWatcher(pWatcherVec)} → {@code SendMsgToWatchers}。
     * Java 底层：委托给 {@link SightSystem#sendMsgToAllWatcher(Message, int)}。
     *
     * @param msg    要广播的消息
     * @param msgId 消息 ID（protobuf MsgID 的 int 值）
     */
    public void sendMsgToAllWatcher(Message msg, int msgId) {
        notifyGateway.sendMsgToAllWatcher(msg, msgId);
    }

    /**
     * 对齐 C++ {@code SendMsgToAllWatcher(sMsg, n32MsgID, pGU)}（带延迟）：
     * 向能看见指定对象的 watcher 发送消息，支持延迟发送。
     *
     * @param objGuid     对象的 GUID（能看见该对象的 watcher 才会收到消息）
     * @param msg         要发送的消息
     * @param msgId      消息 ID（protobuf MsgID 的 int 值）
     * @param delayTimeMs 延迟时间（毫秒），0 或负数表示立即发送
     */
    public void sendMsgToAllWatcher(long objGuid, Message msg, int msgId, long delayTimeMs) {
        notifyGateway.sendMsgToAllWatcher(objGuid, msg, msgId, delayTimeMs);
    }

    /**
     * 对齐 C++ {@code SendMsgToAllWatcher(sMsg, n32MsgID)}（带延迟）：
     * 向战斗中所有 watcher 广播消息，支持延迟发送。
     *
     * @param msg         要广播的消息
     * @param msgId      消息 ID（protobuf MsgID 的 int 值）
     * @param delayTimeMs 延迟时间（毫秒），0 或负数表示立即发送
     */
    public void sendMsgToAllWatcher(Message msg, int msgId, long delayTimeMs) {
        notifyGateway.sendMsgToAllWatcher(msg, msgId, delayTimeMs);
    }

    /**
     * 对齐 C++ {@code SendMsgToWatchers}：向指定的 watcher 集合发送消息。
     * <p>
     * 可用于：向 OB 观众单独发送、向特定分组发送等场景。
     *
     * @param msg          要发送的消息
     * @param msgId       消息 ID（protobuf MsgID 的 int 值）
     * @param watcherGuids 目标 watcher 的 GUID 集合
     */
    public void sendMsgToWatchers(Message msg, int msgId, Set<Long> watcherGuids) {
        notifyGateway.sendMsgToWatchers(msg, msgId, watcherGuids);
    }

    /**
     * 对齐 C++ {@code SendMsgToWatchers}：向指定的 watcher 集合发送消息，支持延迟发送。
     *
     * @param msg          要发送的消息
     * @param msgId       消息 ID（protobuf MsgID 的 int 值）
     * @param watcherGuids 目标 watcher 的 GUID 集合
     * @param delayTimeMs 延迟时间（毫秒），0 或负数表示立即发送
     */
    public void sendMsgToWatchers(Message msg, int msgId, Set<Long> watcherGuids, long delayTimeMs) {
        notifyGateway.sendMsgToWatchers(msg, msgId, watcherGuids, delayTimeMs);
    }

    /**
     * 按类型发送消息（对齐 C++ {@code SendMsgToWatchersByType}）。
     *
     * @param sightType   消息发送类型
     * @param msg         要发送的消息
     * @param msgId      消息 ID（protobuf MsgID 的 int 值）
     * @param watcherGuids 目标 watcher 的 GUID 集合
     * @param delayTimeMs 延迟时间（毫秒），0 或负数表示立即发送
     */
    public void sendMsgToWatchersByType(SightMsgType sightType, Message msg, int msgId,
        Set<Long> watcherGuids, long delayTimeMs) {
        notifyGateway.sendMsgToWatchersByType(sightType, msg, msgId, watcherGuids, delayTimeMs);
    }

    /**
     * 向自身玩家和 OB 观众发送消息（对齐 C++ {@code SendMsgToSelfAndOB}）。
     *
     * @param msg           要发送的消息
     * @param msgId        消息 ID（protobuf MsgID 的 int 值）
     * @param selfUserGuid 自身玩家 GUID
     */
    public void sendMsgToSelfAndOB(Message msg, int msgId, long selfUserGuid) {
        notifyGateway.sendMsgToSelfAndOB(msg, msgId, selfUserGuid);
    }

    /**
     * 仅向 OB 观众发送消息（对齐 C++ {@code SendMsgToOB}）。
     *
     * @param msg   要发送的消息
     * @param msgId 消息 ID（protobuf MsgID 的 int 值）
     */
    public void sendMsgToOB(Message msg, int msgId) {
        notifyGateway.sendMsgToOB(msg, msgId);
    }

    // ==== ForceMove 下行协议（对齐 C++ MoveEffect -> GSToGC NotifySkillModelStartForceMove 系列） ====

    public void notifySkillModelStartForceMove(long guid, int effectId, Position beginPos, Vector3 dir, int speed) {
        notifyGateway.notifySkillModelStartForceMove(guid, effectId, beginPos, dir, speed);
    }

    public void notifySkillModelStartForceMoveStop(long guid, int effectId, Position pos) {
        notifyGateway.notifySkillModelStartForceMoveStop(guid, effectId, pos);
    }

    public void notifySkillModelStartForceMoveTeleport(long guid,
        int effectId,
        Position beginPos,
        Vector3 beginDir,
        Position tarPos) {
        notifyGateway.notifySkillModelStartForceMoveTeleport(guid, effectId, beginPos, beginDir, tarPos);
    }

    // ==================== 技能效果模型同步（对齐 GSToGC SkillModel* 协议） ====================

    public void notifySkillModelEmit(long guid,
        int effectId,
        int uniqueId,
        Vector3 dir,
        long targetGuid,
        Position targetPos,
        boolean ifAbsorbSkill) {
        notifyService.notifySkillModelEmit(guid, effectId, uniqueId, dir, targetGuid, targetPos, ifAbsorbSkill);
    }

    public void notifySkillModelEmitDestroy(long anchorGuid, int uniqueId) {
        notifyService.notifySkillModelEmitDestroy(anchorGuid, uniqueId);
    }

    /**
     * 回旋镖飞行道具转向（对齐 C++ `NotifyTurnEmitObjectToGC` / `GSToGC.NotifySkillModelEmitTurn`）。
     * <p>
     * C++ 侧实际只填了 guid + progectid；这里补齐 effectid，便于客户端侧定位资源。
     */
    public void notifySkillModelEmitTurn(long guid, int effectId, int projectileId) {
        notifyService.notifySkillModelEmitTurn(guid, effectId, projectileId);
    }

    public void notifySkillModelHitTarget(long casterGuid, int effectId, long targetGuid) {
        notifyGateway.notifySkillModelHitTarget(casterGuid, effectId, targetGuid);
    }

    public void notifySkillModelRange(long guid, int effectId, int uniqueId, Vector3 dir, Position pos) {
        notifyGateway.notifySkillModelRange(guid, effectId, uniqueId, dir, pos);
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

    public void notifySkillModelRangeEndInSpecialSight(int specialGroup, long guid, int uniqueId) {
        notifyService.notifySkillModelRangeEndInSpecialSight(specialGroup, guid, uniqueId);
    }

    public void notifySkillModelRangeEnd(long guid, int uniqueId) {
        notifySkillModelRangeEnd(guid, uniqueId, null);
    }

    public void notifySkillModelRangeEnd(long guid, int uniqueId, Position pos) {
        notifyGateway.notifySkillModelRangeEnd(guid, uniqueId, pos);
    }

    public void notifySkillModelLeading(long guid, int effectId, int uniqueId, long targetGuid, int state) {
        notifyGateway.notifySkillModelLeading(guid, effectId, uniqueId, targetGuid, state);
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

    public void notifySkillModelSummonEffect(long casterGuid, int effectId, long npcGuid) {
        notifyService.notifySkillModelSummonEffect(casterGuid, effectId, npcGuid);
    }

    public void notifySummonLifeTime(long anchorGuid,
        long npcGuid,
        int lifeTimeMs,
        int restTimeMs,
        Position pos,
        Vector3 dir) {
        notifyGateway.notifySummonLifeTime(anchorGuid, npcGuid, lifeTimeMs, restTimeMs, pos, dir);
    }

    /**
     * 对齐 C++ `SendAltarIco`：把祭坛/建筑当前的“已放兵”图标发给当前可见 watcher。
     */
    public void notifyAltarBSIco(long altarGuid, int objType, int opType) {
        notifyGateway.notifyAltarBSIco(altarGuid, objType, opType);
    }

    /**
     * 对齐 C++ `SetHoldNPCState + SendAltarIco` 的最小闭环：更新祭坛建筑 icon 运行态，并向当前 watcher 同步 Add/Del。
     */
    public void updateAltarHeldNpcIcon(long altarGuid, int objType, long ownerGuid, boolean enabled) {
        if (gateHelper.guardVoid(altarGuid <= 0,
            new UpdateAltarHeldNpcIconCommand(altarGuid, objType, ownerGuid, enabled))) {
            return;
        }
        notifyService.updateAltarHeldNpcIcon(altarGuid, objType, ownerGuid, enabled);
    }

    public long notifySkillModelStartLink(long guid,

        Position beginPos,
        long targetGuid,
        int effectId,
        int uniqueId,
        boolean useCasterPosAsStartPoint) {
        return notifyGateway.notifySkillModelStartLink(guid, beginPos, targetGuid, effectId, uniqueId,
            useCasterPosAsStartPoint);
    }

    public long notifySkillModelStartLink(long guid, Position beginPos, long targetGuid, int effectId, int uniqueId) {
        return notifySkillModelStartLink(guid,
            beginPos,
            targetGuid,
            effectId,
            uniqueId,
            /*useCasterPosAsStartPoint=*/true);
    }

    public void notifySkillModelStopLink(long anchorGuid, int uniqueId) {
        notifyGateway.notifySkillModelStopLink(anchorGuid, uniqueId);
    }

    public void notifySkillModelPurification(long guid, long targetGuid, int effectId) {
        notifyGateway.notifySkillModelPurification(guid, targetGuid, effectId);
    }

    public void notifyPassitiveSkillRelease(long guid, int passiveSkillId, int timeLeftMillis) {
        notifyGateway.notifyPassitiveSkillRelease(guid, passiveSkillId, timeLeftMillis);
    }

    public void notifyCurCp(long targetGuid, int personCp, int teamCp) {
        notifyGateway.notifyCurCp(targetGuid, personCp, teamCp);
    }

    /** 注入本场消息路由器；由 BattleSessionRuntimeFactory 从 BattleComponent 装配，转发到承载者。 */
    public void setBattleMessageRouter(BattleMessageRouter battleMessageRouter) {
        messageGateway.setBattleMessageRouter(battleMessageRouter);
    }

    /** 注入本场心跳阶段推进入口；由 BattleSessionRuntimeFactory 装配。 */
    public void setHeartbeatTickDelegate(LongConsumer heartbeatTickDelegate) {
        this.heartbeatTickDelegate = heartbeatTickDelegate;
    }

    public void setBattleOutbound(BattleOutbound battleOutbound) {
        this.battleOutbound = battleOutbound;
    }

    public void setBattleUnicastOutbound(BattleUnicastOutbound battleUnicastOutbound) {
        this.battleUnicastOutbound = battleUnicastOutbound;
    }

    public void setPlayerBattleStatsProvider(LongFunction<BattleUserInfo> playerBattleStatsProvider) {
        this.playerBattleStatsProvider = playerBattleStatsProvider != null ? playerBattleStatsProvider
            : new NullPlayerBattleStatsProvider();
        unitEventBridgeService.setPlayerBattleStatsProvider(this.playerBattleStatsProvider);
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

    /**
     * 给指定 watcher 补发某个英雄的当前 HeroInfo 快照（对齐 C++ `CSSHero::OnAppearInSight`）。
     */
    public void sendHeroInfoSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        notifyGateway.sendHeroInfoSnapshotToWatcher(watcherGuid, unit);
    }

    public void notifyHeroInfoChanged(long heroObjGuid) {
        notifyGateway.notifyHeroInfoChanged(heroObjGuid);
    }

    public void notifySkillInfoChanged(long heroObjGuid) {
        notifyGateway.notifySkillInfoChanged(heroObjGuid);
    }

    public void notifyGoodsInfoChanged(long heroObjGuid) {
        notifyService.notifyGoodsInfoChanged(heroObjGuid);
    }

    public void notifyFuryValueChanged(long heroObjGuid) {
        notifyService.notifyFuryValueChanged(heroObjGuid);
    }

    public void notifyFuryStateChanged(long heroObjGuid) {
        notifyGateway.notifyFuryStateChanged(heroObjGuid);
    }

    /**
     * 对齐 C++ `GetSSMapFuncDelayTimeCfg(eDelay_Solder)`：配置 battle 内冲线解锁延时。
     */
    public void setBattleRushDelayMillis(long battleRushDelayMillis) {
        this.battleRushDelayMillis = Math.max(0L, battleRushDelayMillis);
    }

    /**
     * 对齐 C++ `CSSBattle::UserReconnectToBattleSS`：重连后先重建世界可见快照，再补自己英雄的私有快照。
     */
    public void sendReconnectWorldSnapshots(long playerGuid) {
        if (gateHelper.guardVoid(playerGuid <= 0, new SendReconnectWorldSnapshotsCommand(playerGuid))) {
            return;
        }

        // 对齐 C++ CSSBattle::UserReconnectToBattleSS：先调用 RemoveISSUserToSight 清理旧的视野注册
        Long heroObjGuid = getPlayerHeroObjGuid(playerGuid);
        if (heroObjGuid != null && heroObjGuid > 0) {
            GameUnit unit = getUnit(heroObjGuid);
            if (unit != null) {
                GameObjectCamp camp = unit.getCamp();
                if (camp != null) {
                    sightSystem.removeUserFromSight(playerGuid, camp);
                }
            }
        }

        // 对齐 C++ CSSBattle::UserReconnectToBattleSS：调用 AddISSUserToSight(piUser, pHero->GetCampID())
        addUserToSightForReconnect(playerGuid);

        sendReconnectBattleTimingSnapshots(playerGuid);

        sightSystem.rebuildWatcherVisibilityForReconnect(
            playerGuid,
            playerRuntimeService.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            unitRegistry.getUnitsMap());

        broadcastBattleHeroInfoSnapshot();

        if (heroObjGuid != null && heroObjGuid > 0) {
            GameUnit unit = getUnit(heroObjGuid);
            if (unit instanceof Hero hero && (hero.isDead() || hero.isReliving())) {
                long nowMillis = System.currentTimeMillis();
                long remainMillis = Math.max(0L, hero.getReliveEndTimeMillis() - nowMillis);
                int remainTimes = (int) Math.min(Integer.MAX_VALUE, remainMillis);
                notifyHeroRebornTimes(playerGuid, hero, remainTimes, false);
            }
        }

        sendReconnectHeroPrivateSnapshots(playerGuid);
    }

    private void sendReconnectBattleTimingSnapshots(long playerGuid) {
        if (playerGuid <= 0 || battleUnicastOutbound == null) {
            return;
        }

        long nowMillis = System.currentTimeMillis();
        refreshBattleRushTimingState(nowMillis);
        sendBattleDelayTimeSnapshotToUser(playerGuid, nowMillis);
        sendBattleSpanTimeSnapshotToUser(playerGuid);
    }

    private void refreshBattleRushTimingState(long nowMillis) {
        if (battleInProgressStartTimeMillis <= 0 || battleRushNpcUnlocked) {
            return;
        }
        if (battleRushDelayMillis <= 0) {
            battleRushNpcUnlocked = true;
            battleRushNpcTimeMillis = battleInProgressStartTimeMillis;
            return;
        }

        long elapsedMillis = Math.max(0L, nowMillis - battleInProgressStartTimeMillis);
        if (elapsedMillis >= battleRushDelayMillis) {
            battleRushNpcUnlocked = true;
            battleRushNpcTimeMillis = nowMillis;
        }
    }

    private void sendBattleDelayTimeSnapshotToUser(long playerGuid, long nowMillis) {
        if (battleUnicastOutbound == null
            || battleInProgressStartTimeMillis <= 0
            || battleRushNpcUnlocked
            || battleRushDelayMillis <= 0) {
            return;
        }

        long elapsedMillis = Math.max(0L, nowMillis - battleInProgressStartTimeMillis);
        long delayMillis = battleRushDelayMillis - elapsedMillis;
        if (delayMillis <= 0) {
            return;
        }

        GSToGC.BattleDelayTime msg = GSToGC.BattleDelayTime.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleDelayTime)
            .setDelayTime(delayMillis)
            .build();
        battleUnicastOutbound.sendToUser(
            playerGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleDelayTime_VALUE,
            msg.toByteArray());
    }

    private void sendBattleSpanTimeSnapshotToUser(long playerGuid) {
        if (battleUnicastOutbound == null || !battleRushNpcUnlocked || battleRushNpcTimeMillis <= 0) {
            return;
        }

        GSToGC.BattleSpanTime msg = GSToGC.BattleSpanTime.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleSpanTime)
            .setSpanTime(battleRushNpcTimeMillis)
            .build();
        battleUnicastOutbound.sendToUser(
            playerGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleSpanTime_VALUE,
            msg.toByteArray());
    }

    @Override
    public void takeDamage(GameUnit unit, int damage) {
        unitCapabilityGateway.takeDamage(unit, damage);
    }

    @Override
    public void takeDamage(GameUnit unit, int damage, GameUnit attacker) {
        unitCapabilityGateway.takeDamage(unit, damage, attacker);
    }

    @Override
    public void takeFinalDamage(GameUnit unit, int damage, GameUnit attacker) {
        unitCapabilityGateway.takeFinalDamage(unit, damage, attacker);
    }

    @Override
    public void takeFinalDamage(GameUnit unit, int damage) {
        unitCapabilityGateway.takeFinalDamage(unit, damage);
    }

    @Override
    public int takeFinalDamageWithPassive(GameUnit unit, int damage, GameUnit attacker,
        boolean normalAttack, boolean critical, int rawHurtValue, long currentTimeMillis) {
        return unitCapabilityGateway.takeFinalDamageWithPassive(unit, damage, attacker, normalAttack,
            critical, rawHurtValue, currentTimeMillis);
    }

    @Override
    public int takeFinalDamageWithPassive(GameUnit unit, int damage, GameUnit attacker,
        boolean normalAttack, int rawHurtValue) {
        return unitCapabilityGateway.takeFinalDamageWithPassive(unit, damage, attacker, normalAttack,
            rawHurtValue);
    }

    @Override
    public int takeFinalDamageWithPassive(GameUnit unit, int damage, GameUnit attacker,
        boolean normalAttack, boolean critical, int rawHurtValue) {
        return unitCapabilityGateway.takeFinalDamageWithPassive(unit, damage, attacker, normalAttack,
            critical, rawHurtValue);
    }

    @Override
    public void die(GameUnit unit) {
        unitCapabilityGateway.die(unit);
    }

    @Override
    public void die(GameUnit unit, GameUnit killer) {
        unitCapabilityGateway.die(unit, killer);
    }

    @Override
    public void revive(GameUnit unit, int healthPercent) {
        unitCapabilityGateway.revive(unit, healthPercent);
    }

    @Override
    public void reviveTo(GameUnit unit, int targetHp, int targetMp) {
        unitCapabilityGateway.reviveTo(unit, targetHp, targetMp);
    }

    @Override
    public void clearShield(GameUnit unit) {
        unitCapabilityGateway.clearShield(unit);
    }

    @Override
    public void applyShield(GameUnit unit, int amount, long currentTimeMillis,
        long durationMillis, boolean stackable) {
        unitCapabilityGateway.applyShield(unit, amount, currentTimeMillis, durationMillis, stackable);
    }

    @Override
    public void restoreHealth(GameUnit unit, int amount) {
        unitCapabilityGateway.restoreHealth(unit, amount);
    }

    @Override
    public void restoreHealth(GameUnit unit, int amount, GSToGC.HPMPChangeReason reason) {
        unitCapabilityGateway.restoreHealth(unit, amount, reason);
    }

    @Override
    public boolean consumeHealth(GameUnit unit, int amount, GSToGC.HPMPChangeReason reason) {
        return unitCapabilityGateway.consumeHealth(unit, amount, reason);
    }

    @Override
    public void restoreMana(GameUnit unit, int amount) {
        unitCapabilityGateway.restoreMana(unit, amount);
    }

    @Override
    public void checkDeadState(GameUnit unit) {
        unitCapabilityGateway.checkDeadState(unit);
    }

    @Override
    public void startMove(GameUnit unit, Vector3 direction, double speed) {
        unitCapabilityGateway.startMove(unit, direction, speed);
    }

    @Override
    public void moveToPosition(GameUnit unit, double targetX, double targetZ, double speed) {
        unitCapabilityGateway.moveToPosition(unit, targetX, targetZ, speed);
    }

    @Override
    public void moveToPositionWithPath(GameUnit unit, List<WorldPoint> path,
        double targetX, double targetZ, double speed) {
        unitCapabilityGateway.moveToPositionWithPath(unit, path, targetX, targetZ, speed);
    }

    @Override
    public void startForceMove(GameUnit unit, Vector3 direction, double speed, long durationMillis) {
        unitCapabilityGateway.startForceMove(unit, direction, speed, durationMillis);
    }

    @Override
    public void startForceMove(GameUnit unit, Vector3 direction, double speed,
        long durationMillis, boolean ifImpact) {
        unitCapabilityGateway.startForceMove(unit, direction, speed, durationMillis, ifImpact);
    }

    @Override
    public void startForceMove(GameUnit unit, int effectId, Vector3 direction, double speed,
        long durationMillis, boolean ifImpact, MoveHolder holder) {
        unitCapabilityGateway.startForceMove(unit, effectId, direction, speed, durationMillis, ifImpact, holder);
    }

    @Override
    public boolean tryStartForceMove(GameUnit unit, int effectId, Vector3 direction, double speed,
        long durationMillis, boolean ifImpact, MoveHolder holder) {
        return unitCapabilityGateway.tryStartForceMove(unit, effectId, direction, speed, durationMillis,
            ifImpact, holder);
    }

    @Override
    public void updateMove(GameUnit unit, long currentTime, long deltaTime) {
        unitCapabilityGateway.updateMove(unit, currentTime, deltaTime);
    }

    @Override
    public void stopMove(GameUnit unit) {
        unitCapabilityGateway.stopMove(unit);
    }

    @Override
    public void stopMove(GameUnit unit, boolean finished) {
        unitCapabilityGateway.stopMove(unit, finished);
    }

    @Override
    public void teleportTo(GameUnit unit, Position dst) {
        unitCapabilityGateway.teleportTo(unit, dst);
    }

    @Override
    public void markPathFindFailed(GameUnit unit, long nowMillis) {
        unitCapabilityGateway.markPathFindFailed(unit, nowMillis);
    }

    @Override
    public void heal(GameUnit unit, int amount) {
        unitCapabilityGateway.heal(unit, amount);
    }

    @Override
    public void modifyAttribute(GameUnit unit, AttributeType type, double delta) {
        unitCapabilityGateway.modifyAttribute(unit, type, delta);
    }

    @Override
    public void addPhysicalAttack(GameUnit unit, int value) {
        unitCapabilityGateway.addPhysicalAttack(unit, value);
    }

    @Override
    public void multiplyPhysicalAttack(GameUnit unit, float multiplier) {
        unitCapabilityGateway.multiplyPhysicalAttack(unit, multiplier);
    }

    @Override
    public void addMagicAttack(GameUnit unit, int value) {
        unitCapabilityGateway.addMagicAttack(unit, value);
    }

    @Override
    public void multiplyMagicAttack(GameUnit unit, float multiplier) {
        unitCapabilityGateway.multiplyMagicAttack(unit, multiplier);
    }

    @Override
    public void addPhysicalDefense(GameUnit unit, int value) {
        unitCapabilityGateway.addPhysicalDefense(unit, value);
    }

    @Override
    public void multiplyPhysicalDefense(GameUnit unit, float multiplier) {
        unitCapabilityGateway.multiplyPhysicalDefense(unit, multiplier);
    }

    @Override
    public void addMagicDefense(GameUnit unit, int value) {
        unitCapabilityGateway.addMagicDefense(unit, value);
    }

    @Override
    public void multiplyMagicDefense(GameUnit unit, float multiplier) {
        unitCapabilityGateway.multiplyMagicDefense(unit, multiplier);
    }

    @Override
    public void addMoveSpeed(GameUnit unit, int value) {
        unitCapabilityGateway.addMoveSpeed(unit, value);
    }

    @Override
    public void multiplyMoveSpeed(GameUnit unit, float multiplier) {
        unitCapabilityGateway.multiplyMoveSpeed(unit, multiplier);
    }

    @Override
    public void addAttackSpeed(GameUnit unit, int value) {
        unitCapabilityGateway.addAttackSpeed(unit, value);
    }

    @Override
    public void multiplyAttackSpeed(GameUnit unit, float multiplier) {
        unitCapabilityGateway.multiplyAttackSpeed(unit, multiplier);
    }

    @Override
    public boolean changePersonalCp(GameUnit unit, int delta) {
        return unitCapabilityGateway.changePersonalCp(unit, delta);
    }

    @Override
    public boolean changeTeamCp(GameUnit unit, int delta) {
        return unitCapabilityGateway.changeTeamCp(unit, delta);
    }

    @Override
    public void addKill(GameUnit unit, GameUnit victim) {
        unitCapabilityGateway.addKill(unit, victim);
    }

    @Override
    public void recordKillIfNeeded(GameUnit unit, GameUnit attacker, int beforeHp, boolean died) {
        unitCapabilityGateway.recordKillIfNeeded(unit, attacker, beforeHp, died);
    }

    @Override
    public void notifyAttackSpeedChanged(GameUnit unit, int oldAttackSpeed, int newAttackSpeed) {
        unitCapabilityGateway.notifyAttackSpeedChanged(unit, oldAttackSpeed, newAttackSpeed);
    }

    @Override
    public void recoverHealth(GameUnit unit, long currentTime, long deltaTime) {
        unitCapabilityGateway.recoverHealth(unit, currentTime, deltaTime);
    }

    @Override
    public void recoverMana(GameUnit unit, long currentTime, long deltaTime) {
        unitCapabilityGateway.recoverMana(unit, currentTime, deltaTime);
    }

    @Override
    public void heartBeat(GameUnit unit, long currentTime, int tickSpan) {
        unitCapabilityGateway.heartBeat(unit, currentTime, tickSpan);
    }

    @Override
    public void initialize(GameUnit unit) {
        unitCapabilityGateway.initialize(unit);
    }

    @Override
    public void destroy(GameUnit unit) {
        unitCapabilityGateway.destroy(unit);
    }

    @Override
    public void onHeartBeat(GameUnit unit, long currentTime, long deltaTime) {
        unitCapabilityGateway.onHeartBeat(unit, currentTime, deltaTime);
    }

    @Override
    public void beginReliving(GameUnit unit, long reliveEndTimeMillis) {
        partialGateway.beginReliving(unit, reliveEndTimeMillis);
    }

    @Override
    public void endReliving(GameUnit unit) {
        partialGateway.endReliving(unit);
    }

    /**
     * 对齐 C++ `CSSHero::CalculateAssit`：累计助攻并单播 `HeroAssist(131)`。
     */
    public void addHeroAssist(long heroObjGuid) {
        if (heroObjGuid <= 0) {
            return;
        }

        Long playerGuid = resolvePlayerGuidByHeroObjGuid(heroObjGuid);
        GameUnit unit = getUnit(heroObjGuid);
        Hero hero = unit instanceof Hero h ? h : null;
        BattleUserInfo playerStats = playerGuid != null && playerGuid > 0 && playerBattleStatsProvider != null
            ? playerBattleStatsProvider.apply(playerGuid)
            : null;

        int assistCount;
        if (playerStats != null) {
            unitEventBridgeService.recordAssist(playerStats);
            assistCount = Math.max(0, playerStats.getAssists());
            if (hero != null) {
                hero.setAssistCount(assistCount);
            }
        } else if (hero != null) {
            GameUnitUtils.getBehaviorAccess(hero).addAssist(hero);
            assistCount = Math.max(0, hero.getAssistCount());
        } else {
            return;
        }

        if (playerGuid == null || playerGuid <= 0 || battleUnicastOutbound == null) {
            return;
        }

        GSToGC.HeroAssist msg = GSToGC.HeroAssist.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroAssist)
            .setGuid(heroObjGuid)
            .setAssist(assistCount)
            .build();
        battleUnicastOutbound.sendToUser(
            playerGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroAssist_VALUE,
            msg.toByteArray());
    }

    private void broadcastBattleHeroInfoSnapshot() {

        if (battleOutbound == null) {
            return;
        }

        GSToGC.BroadcastBattleHeroInfo.Builder msg = GSToGC.BroadcastBattleHeroInfo.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_BroadcastBattleHeroInfo);

        for (var entry : playerRuntimeService.getPlayerRegistry().getPlayerToHeroObjGuidMap().entrySet()) {
            Long playerGuid = entry.getKey();
            Long heroObjGuid = entry.getValue();
            if (playerGuid == null || playerGuid <= 0 || heroObjGuid == null || heroObjGuid <= 0) {
                continue;
            }

            GameUnit unit = getUnit(heroObjGuid);
            if (!(unit instanceof Hero hero)) {
                continue;
            }

            BattleUserInfo playerStats =
                playerBattleStatsProvider != null ? playerBattleStatsProvider.apply(playerGuid) : null;
            String nickname =
                playerStats != null && playerStats.getNickname() != null && !playerStats.getNickname().isBlank()
                    ? playerStats.getNickname()
                    : hero.getNickname();
            int heroTypeId =
                playerStats != null && playerStats.getCharacterTypeId() != null && playerStats.getCharacterTypeId() > 0
                    ? playerStats.getCharacterTypeId()
                    : hero.getHeroTypeId();
            int assist = playerStats != null
                ? Math.max(0, playerStats.getAssists())
                : Math.max(0, hero.getAssistCount());

            msg.addHeroinfo(GSToGC.BroadcastBattleHeroInfo.HeroInfo.newBuilder()
                .setGuid(hero.getObjectId())
                .setMasterguid(playerGuid)
                .setNickname(nickname != null ? nickname : "")
                .setLevel(Math.max(1, hero.getLevel()))
                .setCampid(hero.getCamp() != null ? hero.getCamp().getCode() : 0)
                .setKills(playerStats != null ? Math.max(0, playerStats.getKills()) : 0)
                .setDeadtimes(playerStats != null ? Math.max(0, playerStats.getDeaths()) : 0)
                .setHp(Math.max(0, hero.getCurrentHealth()))
                .setMp(Math.max(0, hero.getCurrentMana()))
                .setHeroid(Math.max(0, heroTypeId))
                .setHeadid(Math.max(0, heroTypeId))
                .setPos(playerStats != null ? Math.max(0, playerStats.getPosition()) : 0)
                .setAssist(Math.max(0, assist))
                .build());
        }

        if (msg.getHeroinfoCount() <= 0) {
            return;
        }

        battleOutbound.broadcast(
            battleId,
            msg.build(),
            GSToGC.MsgID.eMsgToGCFromGS_BroadcastBattleHeroInfo_VALUE);
    }

    /**
     * 对齐 C++ `CSSHero::UserAskReconnect`：给重连玩家单播自己英雄当前私有快照（GoodsInfo/SkillInfo/Fury/AbsorbInfo）。
     */
    public void sendReconnectHeroPrivateSnapshots(long playerGuid) {
        if (gateHelper.guardVoid(playerGuid <= 0, new SendReconnectHeroPrivateSnapshotsCommand(playerGuid))) {
            return;
        }

        Long heroObjGuid = getPlayerHeroObjGuid(playerGuid);
        if (heroObjGuid == null || heroObjGuid <= 0) {
            return;
        }

        GameUnit unit = getUnit(heroObjGuid);
        notifyService.sendGoodsInfoSnapshotToWatcher(playerGuid, unit);
        notifyService.sendSkillInfoSnapshotToWatcher(playerGuid, unit);
        notifyService.sendFuryValueSnapshotToWatcher(playerGuid, unit);
        notifyService.sendFuryStateSnapshotToWatcher(playerGuid, unit);
        notifyService.sendAbsorbInfoSnapshotToWatcher(playerGuid, unit);
    }

    /**
     * 对齐 C++ `CSSHero::UserAskReconnect`：仅给重连玩家单播自己英雄当前 FuryValue/FuryState。
     */
    public void sendReconnectHeroFurySnapshots(long playerGuid) {
        if (gateHelper.guardVoid(playerGuid <= 0, new SendReconnectHeroFurySnapshotsCommand(playerGuid))) {
            return;
        }

        Long heroObjGuid = getPlayerHeroObjGuid(playerGuid);
        if (heroObjGuid == null || heroObjGuid <= 0) {
            return;
        }

        GameUnit unit = getUnit(heroObjGuid);
        notifyService.sendFuryValueSnapshotToWatcher(playerGuid, unit);
        notifyService.sendFuryStateSnapshotToWatcher(playerGuid, unit);
    }

    public void notifyHeroRebornTimes(long userId, Hero hero, int remainTimes, boolean includeGold) {

        notifyService.notifyHeroRebornTimes(userId, hero, remainTimes, includeGold);
    }

    /**
     * 对齐 C++ `CSSBattle::PostMsgToGC_NotifyHeroReborn()`：通知英雄复活
     * 使用 SendMsgToSelfAndOB 发送，只发给英雄主人和OB观众
     */
    public void notifyHeroReborn(long heroObjGuid) {
        notifyService.notifyHeroReborn(heroObjGuid);
    }

    /**
     * 对齐 C++ 复活成功消息：通知购买复活成功
     * 使用 SendMsgToSelfAndOB 发送，只发给英雄主人和OB观众
     */
    public void notifyBuyRebornSuccess(long heroObjGuid) {
        notifyService.notifyBuyRebornSuccess(heroObjGuid);
    }

    /**
     * 对齐 C++ CSSBattle::AskRebornHero（SSBattle_AskHandler.cpp:131-150）：死亡满复活时间后的自动复活。
     *
     * <p>BattleSession 只做单行委托，复活的编排细节在 BattleRecoveryAppUtils。</p>
     *
     * @param heroObjGuid 英雄 objGuid
     * @return true=已执行复活
     */
    public boolean rebornHero(long heroObjGuid) {
        return BattleRecoveryAppUtils.autoRebornHero(this, heroObjGuid);
    }

    /**
     * 给指定 watcher 补发某个召唤物的当前寿命快照（对齐 C++ `SendSummonLifeMsg` 的附加同步语义）。
     */
    public void sendSummonLifeSnapshotToWatcher(long watcherGuid, GameUnit unit, long nowMillis) {
        notifyGateway.sendSummonLifeSnapshotToWatcher(watcherGuid, unit, nowMillis);
    }

    /**
     * 给指定 watcher 补发某个祭坛建筑的当前 icon 快照（对齐 C++ `CheckGUnitNPCICO`）。
     */
    public void sendAltarIconSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        notifyGateway.sendAltarIconSnapshotToWatcher(watcherGuid, unit);
    }

    /**
     * 给指定 watcher 补发某个对象的“当前动作状态快照”（对齐 C++ watcher 新进入视野时的补发行为）。
     */
    public void sendStateSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        notifyGateway.sendStateSnapshotToWatcher(watcherGuid, unit);
    }

    public long getCreationTime() {
        return lookupGateway.getCreationTime();
    }

    public long getCreateTime() {
        return runtimeState.getCreationTime();
    }

    public long getCurrentBattleTimeMillis() {
        return lookupGateway.getCurrentBattleTimeMillis();
    }

    void setCurrentBattleTimeMillis(long currentBattleTimeMillis) {
        runtimeState.setCurrentBattleTimeMillis(Math.max(0L, currentBattleTimeMillis));
    }

    public void bindPlayerHeroObjGuid(long playerId, long heroObjGuid) {
        if (gateHelper.guardVoid(playerId == 0, new BindPlayerHeroObjGuidCommand(playerId, heroObjGuid))) {
            return;
        }

        // 允许 heroObjGuid==0：用于 OB/旁观者（没有可控英雄但需要加入 watcher 集合）。
        playerRuntimeService.bindPlayerHeroObjGuid(playerId, heroObjGuid);
    }

    public Long getPlayerHeroObjGuid(long playerId) {
        return lookupGateway.getPlayerHeroObjGuid(playerId);
    }

    public void initHeroRuntime(long heroObjGuid, int camp, int heroTypeId, int x, int z, int angle) {
        if (gateHelper.guardVoid(heroObjGuid == 0,
            new InitHeroRuntimeCommand(heroObjGuid, camp, heroTypeId, x, z, angle))) {
            return;
        }

        playerRuntimeService.initHeroRuntime(heroObjGuid, camp, heroTypeId, x, z, angle);
    }

    public void updateHeroPos(long heroObjGuid, int x, int z, int angle) {
        if (gateHelper.guardVoid(heroObjGuid <= 0, new UpdateHeroPosCommand(heroObjGuid, x, z, angle))) {
            return;
        }

        playerRuntimeService.updateHeroPos(heroObjGuid, x, z, angle);
    }

    public HeroRuntime getHeroRuntime(long heroObjGuid) {
        return partialGateway.getHeroRuntime(heroObjGuid);
    }

    public java.util.Collection<HeroRuntime> getAllHeroRuntimes() {
        return playerRuntimeService.getAllHeroRuntimes();
    }

    public void setWantUseSkill(long playerId,
        int skillId,
        long targetObjGuid,
        double targetX,
        double targetZ,
        long nowMillis) {
        if (gateHelper.guardVoid(playerId <= 0 || skillId <= 0 || targetObjGuid <= 0,
            new SetWantUseSkillCommand(playerId, skillId, targetObjGuid, targetX, targetZ, nowMillis))) {
            return;
        }
        HeroAiState heroAi = resolveHeroAi(playerId);
        if (heroAi != null) {
            HeroAiStateUtils.startSkillChase(heroAi, skillId, targetObjGuid, targetX, targetZ, nowMillis);
        }
    }

    public boolean isChasingSkill(long playerId) {
        HeroAiState heroAi = resolveHeroAi(playerId);
        return heroAi != null && heroAi.isChasingSkill();
    }

    public void refreshWantUseSkillMoveTarget(long playerId, double targetX, double targetZ, long nowMillis) {
        if (gateHelper.guardVoid(playerId <= 0,
            new RefreshWantUseSkillMoveTargetCommand(playerId, targetX, targetZ, nowMillis))) {
            return;
        }
        HeroAiState heroAi = resolveHeroAi(playerId);
        if (heroAi != null) {
            HeroAiStateUtils.refreshSkillChaseMoveTarget(heroAi, targetX, targetZ, nowMillis);
        }
    }

    public void clearWantUseSkill(long playerId) {
        if (gateHelper.guardVoid(playerId <= 0, new ClearWantUseSkillCommand(playerId))) {
            return;
        }
        HeroAiState heroAi = resolveHeroAi(playerId);
        if (heroAi != null) {
            HeroAiStateUtils.stopSkillChase(heroAi);
        }
    }

    public void setMoveByPath(long playerId,
        int pathIndex,
        int nodeIndex,
        boolean forward,
        long nowMillis) {
        if (gateHelper.guardVoid(playerId <= 0 || pathIndex < 0 || nodeIndex < 0,
            new SetMoveByPathCommand(playerId, pathIndex, nodeIndex, forward, nowMillis))) {
            return;
        }
        HeroRobotAiState robotAi = resolveRobotAi(playerId);
        if (robotAi != null) {
            HeroAiStateUtils.startMoveByPath(robotAi, pathIndex, nodeIndex, forward, nowMillis);
        }
    }

    public boolean isMovingByPath(long playerId) {
        HeroRobotAiState robotAi = resolveRobotAi(playerId);
        return robotAi != null && robotAi.isMovingByPath();
    }

    public void clearMoveByPath(long playerId) {
        if (gateHelper.guardVoid(playerId <= 0, new ClearMoveByPathCommand(playerId))) {
            return;
        }
        HeroRobotAiState robotAi = resolveRobotAi(playerId);
        if (robotAi != null) {
            HeroAiStateUtils.stopMoveByPath(robotAi);
        }
    }

    public void setAutoAttack(long playerId, long targetObjGuid, long nowMillis) {
        if (gateHelper.guardVoid(playerId <= 0 || targetObjGuid <= 0,
            new SetAutoAttackCommand(playerId, targetObjGuid, nowMillis))) {
            return;
        }
        HeroAiState heroAi = resolveHeroAi(playerId);
        if (heroAi != null) {
            HeroAiStateUtils.startAutoAttack(heroAi, targetObjGuid, nowMillis);
        }
    }

    public boolean isAutoAttacking(long playerId) {
        HeroAiState heroAi = resolveHeroAi(playerId);
        return heroAi != null && heroAi.isAutoAttacking();
    }

    public void clearAutoAttack(long playerId) {
        if (gateHelper.guardVoid(playerId <= 0, new ClearAutoAttackCommand(playerId))) {
            return;
        }
        HeroAiState heroAi = resolveHeroAi(playerId);
        if (heroAi != null) {
            HeroAiStateUtils.stopAutoAttack(heroAi);
        }
    }

    public void setStandAttack(long playerId, long nowMillis) {
        if (gateHelper.guardVoid(playerId <= 0, new SetStandAttackCommand(playerId, nowMillis))) {
            return;
        }
        HeroAiState heroAi = resolveHeroAi(playerId);
        if (heroAi != null) {
            HeroAiStateUtils.enterStandAttack(heroAi, nowMillis);
        }
    }

    public boolean isStandAttacking(long playerId) {
        HeroAiState heroAi = resolveHeroAi(playerId);
        return heroAi != null && heroAi.isStandAttacking();
    }

    public void clearStandAttack(long playerId) {
        if (gateHelper.guardVoid(playerId <= 0, new ClearStandAttackCommand(playerId))) {
            return;
        }
        HeroAiState heroAi = resolveHeroAi(playerId);
        if (heroAi != null) {
            HeroAiStateUtils.stopStandAttack(heroAi);
        }
    }

    public int getPlayerCount() {

        return playerMembershipService.getPlayerCount();
    }

    // ==================== 战斗世界对象管理（正式开打后） ====================

    /** 对齐 C++ `EAltarBornNpcType`：祭坛 icon 添加。 */
    public static final int ALTAR_ICON_OP_ADD = 0;

    /** 对齐 C++ `EAltarBornNpcType`：祭坛 icon 删除。 */
    public static final int ALTAR_ICON_OP_DEL = 1;

    /**
     * @return true 注册成功；false 参数非法或撞号被拒绝（对齐 C++ AddNPC / AddHero 返回 NULL）
     */
    public boolean registerUnit(GameUnit unit) {
        if (unit == null) {
            return false;
        }
        long objGuid = unit.getObjectId();
        if (gateHelper.guardVoid(objGuid <= 0, new RegisterUnitCommand(unit))) {
            return false;
        }
        return worldLifecycleService.registerUnit(unit);
    }

    /**
     * 注销单位：从战斗世界移除并同步客户端消失。
     *
     * 注意：该方法应在 battle 线程内调用（tick/技能效果）。
     */
    public void unregisterUnit(long objGuid, String reason) {
        if (gateHelper.guardVoid(objGuid <= 0, new UnregisterUnitCommand(objGuid, reason))) {
            return;
        }
        Long playerGuid = resolvePlayerGuidByHeroObjGuid(objGuid);
        worldLifecycleService.unregisterUnit(objGuid, reason);
        if (playerGuid != null && playerGuid > 0) {
            clearWantUseSkill(playerGuid);
            clearMoveByPath(playerGuid);
            clearAutoAttack(playerGuid);
            clearStandAttack(playerGuid);
        }

        robotSkillMemory.clear(objGuid);

    }

    /**
     * 绑定 childSightObject：child 跟随 parent 的可见性变化联动出现/消失。
     *
     * 注意：当前阶段 child 仍复用 GOAppear/Disappear 的 objGuid 语义，
     * 因此 childObjGuid 对应的对象需要能在战斗世界（`UnitRegistry`）中被找到并可序列化。
     */
    public void bindChildSightObject(long parentObjGuid, long childObjGuid) {
        if (gateHelper.guardVoid(parentObjGuid <= 0 || childObjGuid <= 0,
            new BindChildSightObjectCommand(parentObjGuid, childObjGuid))) {
            return;
        }
        worldLifecycleService.bindChildSightObject(parentObjGuid, childObjGuid);
    }

    public void unbindChildSightObject(long parentObjGuid, long childObjGuid) {
        if (gateHelper.guardVoid(parentObjGuid <= 0 || childObjGuid <= 0,
            new UnbindChildSightObjectCommand(parentObjGuid, childObjGuid))) {
            return;
        }
        worldLifecycleService.unbindChildSightObject(parentObjGuid, childObjGuid);
    }

    /**
     * 对齐 C++ `CSSGameUnit::ApplyHurt`：暴击时额外广播 `NotifyBlastHurt`（用于客户端表现）。
     */
    public void notifyBlastHurt(long objGuid, int blastHp) {
        notifyGateway.notifyBlastHurt(objGuid, blastHp);
    }

    public GameUnitListener createUnitBroadcastListener(long objGuid) {
        return notifyGateway.createUnitBroadcastListener(objGuid);
    }

    public GuideBattleEventRule getGuideBattleEventRuleIfPresent() {
        return hurtRuleService.getGuideBattleEventRuleIfPresent();
    }

    /** battle 内统一随机源（用于概率触发/暴击/闪避等）。 */
    public Random getRandom() {
        return lookupGateway.getRandom();
    }

    /**
     * battle 内随机：对齐 C++ rand() 的“随取随用”。
     * <p>
     * 注意：尽量在 battle 线程内调用。
     */
    public int nextRandomInt(int bound) {
        return lookupGateway.nextRandomInt(bound);
    }

    public long getRandomSeed() {
        return runtimeContext.getRandomSeed();
    }

    /**
     * 设置受击合法性检查器。
     * <p>
     * 用于对齐 C++ `CSSBattle::CheckObjCanBeHurt` 的可定制规则（例如新手引导限制建筑可受击阶段）。
     */
    public void setObjCanBeHurtChecker(BiPredicate<GameUnit, GameUnit> checker) {
        hurtRuleService.setObjCanBeHurtChecker(checker);
    }

    /**
     * 启用引导/关卡事件规则（脚本化受击分支）。
     * <p>
     * 对齐 C++ `CSSGuideBattle::CheckObjCanBeHurt`：由战场事件动态改变“可受击目标集合”。
     */
    public GuideBattleEventRule enableGuideBattleEventRule() {
        return partialGateway.enableGuideBattleEventRule();
    }

    public void setGuideHeroInvincible(long heroObjGuid, boolean invincible) {
        partialGateway.setGuideHeroInvincible(heroObjGuid, invincible);
    }

    public void onGuideHeroDead(long heroObjGuid) {
        partialGateway.onGuideHeroDead(heroObjGuid);
    }

    public void allowGuideBuildingBeHurt(long buildingObjGuid) {
        hurtRuleService.allowGuideBuildingBeHurt(buildingObjGuid);
    }

    public void allowGuideBuildingTypeBeHurt(int npcTypeId, int objType, int atkType) {
        partialGateway.allowGuideBuildingTypeBeHurt(npcTypeId, objType, atkType);
    }

    public void handleGuideStepComp(long playerId, GCToSS.AskSSGuideStepComp msg) {
        BattleInfo info = getBattleInfo();
        SceneBattleType battleType = info == null ? SceneBattleType.FREE : info.getBattleType();
        if (!supportsGuideBattleSpecialization() || battleType != SceneBattleType.GUIDE1) {
            LOGGER.warn("GuideStepComp rejected: battleId={}, playerId={}, battleType={}, guideSpecialized={}",
                battleId,
                playerId,
                battleType,
                supportsGuideBattleSpecialization());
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

    /**
     * 注册通用野怪刷新点（对齐 C++ `GetWildMonsterCfg` 的运行时入口）。
     */
    public void registerCommonWildMonsterSpawnPoint(int pointId, int level, List<Integer> npcTypeIds,
        int num, boolean random, Position bornPos, Vector3 bornDir,
        long refreshTimeMillis) {
        if (gateHelper.guardVoid(pointId <= 0 || npcTypeIds == null || npcTypeIds.isEmpty(),
            new RegisterCommonWildMonsterSpawnPointCommand(pointId, level, npcTypeIds, num, random, bornPos, bornDir,
                refreshTimeMillis))) {
            return;
        }
        spawnSystem.registerCommonWildMonsterSpawnPoint(pointId, level, npcTypeIds, num, random, bornPos, bornDir,
            refreshTimeMillis);
    }

    /**
     * 设置通用野怪等级刷新延迟（对齐 C++ `SetWildMonsterDelayBorn`）。
     */
    public void setCommonWildMonsterLevelDelay(int level, long delayMillis) {
        if (gateHelper.guardVoid(level <= 0, new SetCommonWildMonsterLevelDelayCommand(level, delayMillis))) {
            return;
        }
        spawnSystem.setCommonWildMonsterLevelDelay(level, delayMillis);
    }

    /** owner 线程 100ms 心跳节拍：单行委托到本场心跳阶段推进系统。 */
    public void processHeartbeatTick(long nowMillis) {
        heartbeatTickDelegate.accept(nowMillis);
    }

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
        if (gateHelper.runVoid(new ReportAltarStrawSolderCommand(playerGuid, altarId, monsterTypeId))) {
            return true;
        }
        if (playerGuid <= 0 || altarId <= 0 || monsterTypeId <= 0) {
            return false;
        }
        return spawnSystem.reportAltarStrawSolder(playerGuid, altarId, monsterTypeId);
    }

    /**
     * 兵线小兵出兵初始化：薄转发到 BattleSpawnSystem（对齐 C++ `InitBattleParamCfg()` 里
     * `m_SolderSev->SetNPCNextBornCDMisec(eDelay_Solder)` 那一段）。
     */
    public void initSolderBorn(int mapId) {
        spawnSystem.initSolderBorn(mapId);
    }

    public void notifyBornSoler(long objGuid, int objType, int campId, Position bornPos) {

        notifyGateway.notifyBornSoler(objGuid, objType, campId, bornPos);
    }

    /**
     * 启用指定 step 的 Guide 出兵配置（对齐 C++ `eDotype_BornSolder -> AddGuideNpc`）。
     */
    public void enableGuideBornSoldierByStep(int mapId, int stepId) {
        if (gateHelper.guardVoid(mapId <= 0 || stepId <= 0,
            new EnableGuideBornSoldierByStepCommand(mapId, stepId))) {
            return;
        }
        spawnSystem.enableGuideBornSoldierByStep(mapId, stepId);
    }

    /**
     * 按 closeTaskId 关闭 Guide 出兵（对齐 C++ `CheckStopBornSolder`）。
     */
    public void disableGuideBornSoldierByCloseStep(int closeStepId) {
        if (gateHelper.guardVoid(closeStepId <= 0,
            new DisableGuideBornSoldierByCloseStepCommand(closeStepId))) {
            return;
        }
        spawnSystem.disableGuideBornSoldierByCloseStep(closeStepId);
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
     * 检查对象是否允许被攻击/扣血。

     * <p>
     * 默认为 true；当存在 checker 时以 checker 为准。
     */
    public boolean checkObjCanBeHurt(GameUnit beHurtObj, GameUnit atkObj) {
        return partialGateway.checkObjCanBeHurt(beHurtObj, atkObj);
    }

    /**
     * 设置 battle 随机种子（测试/调试用）。
     * <p>
     * 注意：应在 battle start 之前调用以避免“半程换 seed”导致随机序列突变。
     */
    public void setRandomSeed(long seed) {

        runtimeContext.setRandomSeed(seed);
    }

    /**
     * 生成召唤物 objguid。
     * 低 32 位最高位标记为 1，尽量避免与英雄 (idx+1) 的低位冲突。
     */
    public long nextSummonObjGuid() {
        return lookupGateway.nextSummonObjGuid();
    }

    /**
     * 静态建筑 NPC 的 objguid：高位 battleId + 低位配置 objIdx（对齐 C++ `AddNPC` 用 objIdx 作 objGUID）。
     *
     * @see BattleRuntimeContext#nextStaticNpcObjGuid(int)
     */
    public long nextStaticNpcObjGuid(int objIdx) {
        return partialGateway.nextStaticNpcObjGuid(objIdx);
    }

    /**
     * 生成战斗内唯一的效果实例 ID（对齐 C++ GetUniqueEffectID：战斗内 INT32 序号）。
     */
    public int nextUniqueEffectId() {
        return lookupGateway.nextUniqueEffectId();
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

    public BattleGoodsRuleUtils getGoodsRuleService() {
        return goodsRuleService;
    }

    public SightSystem getSightSystem() {
        return partialGateway.getSightSystem();
    }

    /** 效果运行时工厂（由 BattleContextView 契约暴露）。 */
    public BattleEffectFactory getEffectFactory() {
        return partialGateway.getEffectFactory();
    }

    /** AI 运行时工厂（由 BattleContextView 契约暴露给运行时对象）。 */
    public BattleAiFactory getAiFactory() {
        return partialGateway.getAiFactory();
    }

    /** 单位运行时工厂（由 BattleContextView 契约暴露给运行时对象）。 */
    public BattleUnitFactory getUnitFactory() {
        return partialGateway.getUnitFactory();
    }

    public UnitRegistry getUnitRegistry() {
        return unitRegistry;
    }

    public PlayerRegistry getPlayerRegistry() {
        return playerRuntimeService.getPlayerRegistry();
    }

    /**
     * 返回「玩家 guid → 英雄 objguid」映射（{@link BattlePlayerLookup} 门面转发）。
     *
     * @return 玩家到英雄的映射；只读视图
     */
    public Map<Long, Long> getPlayerToHeroObjGuidMap() {
        return lookupGateway.getPlayerToHeroObjGuidMap();
    }

    /**
     * 仅供 battle 内逻辑调用：把效果实例交给 battle 级 EffectMgr 统一调度。
     */
    public void addEffect(SkillEffect effect, long nowMillis) {
        addEffect(effect, nowMillis, -1);
    }

    /**
     * 仅供 battle 内逻辑调用：把效果实例交给 battle 级 EffectMgr 统一调度，并允许链路层覆盖 delay。
     */
    public void addEffect(SkillEffect effect, long nowMillis, int triggerDelayOverrideMs) {
        if (gateHelper.guardVoid(effect == null, new AddEffectCommand(effect, nowMillis, triggerDelayOverrideMs))) {
            return;
        }
        // 显式绑定本场战斗的 5 项能力视图：效果链式展开与飞行效果下行均经窄接口取用，
        // 优先于 caster.getSession() 回退；绑定职责上移，使 BattleEffectManager 不依赖聚合契约。
        if (effect != null) {
            effect.bindBattleContext(this, this, this, this, this);
        }
        effectManager.addEffect(effect, nowMillis, triggerDelayOverrideMs);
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
        addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis, startSkillUnit, sourceSkill, null, null);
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

    public void addEffectsFromNextCfgs(List<NextEffectCfg> nextCfgs,
        GameUnit caster,
        List<GameUnit> targets,
        long nowMillis) {
        addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis, null);
    }

    /**
     * 对齐 C++ `GetFatherHeroGUID`：把召唤物/士兵的 master 重映射到父英雄。
     * <p>
     * 说明：该方法仅做对象链路解析，不修改战斗状态。
     */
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

    public GameUnit resolveMasterAsHeroForEffects(GameUnit master) {
        return partialGateway.resolveMasterAsHeroForEffects(master);
    }

    public GameUnit getUnit(long objGuid) {
        return lookupGateway.getUnit(objGuid);
    }

    public java.util.Collection<GameUnit> getAllUnits() {
        return lookupGateway.getAllUnits();
    }

    public SkillManager getSkillManager(long objGuid) {
        return lookupGateway.getSkillManager(objGuid);
    }

    public StatusEffectManager getStatusEffectManager(long objGuid) {
        return lookupGateway.getStatusEffectManager(objGuid);
    }

    public Long resolvePlayerGuidByHeroObjGuid(long heroObjGuid) {
        return lookupGateway.resolvePlayerGuidByHeroObjGuid(heroObjGuid);
    }

    public void setLockedTarget(long playerGuid, long targetObjGuid) {
        if (gateHelper.guardVoid(playerGuid <= 0, new SetLockedTargetCommand(playerGuid, targetObjGuid))) {
            return;
        }

        // 对齐 C++ CSSBattle::AskLockTar：无英雄时直接拒绝（eEC_NullHero），锁定目标落在单位上
        GameUnit hero = resolveHeroUnit(playerGuid);
        if (hero == null) {
            return;
        }
        GameUnitUtils.setLockedTargetObjGuid(hero, targetObjGuid);
    }

    public void setPlayerObserver(long playerGuid, boolean isObserver) {
        if (gateHelper.guardVoid(playerGuid <= 0, new SetPlayerObserverCommand(playerGuid, isObserver))) {
            return;
        }
        playerRuntimeService.setPlayerObserver(playerGuid, isObserver);
    }

    public boolean isPlayerObserver(long playerGuid) {
        return lookupGateway.isPlayerObserver(playerGuid);
    }

    public Long getLockedTarget(long playerGuid) {
        GameUnit hero = resolveHeroUnit(playerGuid);
        if (hero == null) {
            return null;
        }
        // 对齐 C++ GetLockedTargetGUID() < 1 表示未锁定：对外仍以 null 表达，保持既有调用点判定不变
        long locked = hero.getLockedTargetObjGuid();
        return locked > 0 ? locked : null;
    }

    /**
     * 解析玩家当前控制的英雄单位（对齐 C++ CSSUser::GetHero）。
     *
     * @param playerGuid 玩家 guid
     * @return 英雄单位；玩家不存在、为 OB 或单位已移除时返回 null
     */
    private GameUnit resolveHeroUnit(long playerGuid) {
        Long heroObjGuid = playerRuntimeService.getPlayerHeroObjGuid(playerGuid);
        if (heroObjGuid == null || heroObjGuid <= 0) {
            return null;
        }
        return unitRegistry.getUnit(heroObjGuid);
    }

    /**
     * 解析玩家当前控制英雄的 AI 组件（对齐 C++ {@code CSSAI_Hero}）。
     *
     * @param playerGuid 玩家 guid
     * @return 英雄 AI 组件；玩家不存在、为 OB、单位非英雄或已移除时返回 null
     */
    private HeroAiState resolveHeroAi(long playerGuid) {
        GameUnit hero = resolveHeroUnit(playerGuid);
        return hero instanceof Hero heroUnit ? heroUnit.getHeroAi() : null;
    }

    /**
     * 解析玩家当前控制英雄的机器人 AI 组件（对齐 C++ {@code CSSAI_HeroRobot}）。
     *
     * @param playerGuid 玩家 guid
     * @return 机器人 AI 组件；玩家不是 AI 机器人、无英雄或单位已移除时返回 null
     */
    private HeroRobotAiState resolveRobotAi(long playerGuid) {
        HeroAiState heroAi = resolveHeroAi(playerGuid);
        return heroAi instanceof HeroRobotAiState robotAi ? robotAi : null;
    }

    /**
     * 返回玩家当前控制英雄的 AI 组件（对齐 C++ {@code CSSUser::GetHero()->GetAI()}）。
     *
     * <p>供需要读取 AI 运行态细节的调用方使用；只判定「是否处于某状态」时
     * 优先用 {@link #isAutoAttacking} / {@link #isStandAttacking} / {@link #isChasingSkill} /
     * {@link #isMovingByPath}，避免向调用方暴露整个组件。
     *
     * @param playerGuid 玩家 guid
     * @return 英雄 AI 组件；玩家不存在、为 OB、单位非英雄或已移除时返回 null
     */
    public HeroAiState getHeroAi(long playerGuid) {
        return resolveHeroAi(playerGuid);
    }

    public int getMaxPlayers() {
        return maxPlayers;
    }

    public List<BattlePlayer> getPlayers() {
        return playerMembershipService.getPlayers();
    }

    public int getQueueSize() {
        return actorRuntime.getQueueSize();
    }

    public boolean isRunning() {
        return actorRuntime.isRunning();
    }

    public Thread getProcessingThread() {
        return actorRuntime.getProcessingThread();
    }

    @Override
    public void activate(GameUnit unit) {
        unitCapabilityGateway.activate(unit);
    }

    @Override
    public void deactivate(GameUnit unit) {
        unitCapabilityGateway.deactivate(unit);
    }

    @Override
    public void recordDamageTakenForRobotAi(GameUnit unit, int actualDamage, GameUnit attacker, long nowMillis) {
        unitCapabilityGateway.recordDamageTakenForRobotAi(unit, actualDamage, attacker, nowMillis);
    }

    @Override
    public int classifyHurtSourceType(GameUnit attacker) {
        return unitCapabilityGateway.classifyHurtSourceType(attacker);
    }

    @Override
    public int sumDamageTakenForRobotAi(GameUnit unit, long windowMs, int sourceFilter, long nowMillis) {
        return unitCapabilityGateway.sumDamageTakenForRobotAi(unit, windowMs, sourceFilter, nowMillis);
    }

    @Override
    public Set<Long> getRecentHeroAttackerObjGuidsForRobotAi(GameUnit unit, long windowMs, long nowMillis) {
        return unitCapabilityGateway.getRecentHeroAttackerObjGuidsForRobotAi(unit, windowMs, nowMillis);
    }

    @Override
    public Set<Long> getRecentAttackerObjGuidsForAssist(GameUnit unit, long windowMs, long nowMillis) {
        return unitCapabilityGateway.getRecentAttackerObjGuidsForAssist(unit, windowMs, nowMillis);
    }

    @Override
    public void clearRecentDamageTakenRecords(GameUnit unit) {
        unitCapabilityGateway.clearRecentDamageTakenRecords(unit);
    }

    @Override
    public void clearSkillSyncState(GameUnit unit) {
        unitCapabilityGateway.clearSkillSyncState(unit);
    }

    @Override
    public void gainExperience(GameUnit unit, long amount) {
        unitCapabilityGateway.gainExperience(unit, amount);
    }

    @Override
    public void levelUp(GameUnit unit) {
        unitCapabilityGateway.levelUp(unit);
    }

    @Override
    public void gainGold(GameUnit unit, int amount) {
        unitCapabilityGateway.gainGold(unit, amount);
    }

    @Override
    public boolean spendGold(GameUnit unit, int amount) {
        return unitCapabilityGateway.spendGold(unit, amount);
    }

    @Override
    public void applyBuyRebornSuccess(GameUnit unit, int cost) {
        unitCapabilityGateway.applyBuyRebornSuccess(unit, cost);
    }

    @Override
    public void addKillNPC(GameUnit unit) {
        unitCapabilityGateway.addKillNPC(unit);
    }

    @Override
    public void addKillStreak(GameUnit unit) {
        unitCapabilityGateway.addKillStreak(unit);
    }

    @Override
    public void resetKillStreak(GameUnit unit) {
        unitCapabilityGateway.resetKillStreak(unit);
    }

    @Override
    public void addAssist(GameUnit unit) {
        unitCapabilityGateway.addAssist(unit);
    }

    @Override
    public void selectHero(GameUnit unit) {
        unitCapabilityGateway.selectHero(unit);
    }

    @Override
    public void completeLoading(GameUnit unit) {
        unitCapabilityGateway.completeLoading(unit);
    }

    @Override
    public double calculateBattlePower(GameUnit unit) {
        return unitCapabilityGateway.calculateBattlePower(unit);
    }

    @Override
    public void reviveHero(GameUnit unit, int healthPercent) {
        unitCapabilityGateway.reviveHero(unit, healthPercent);
    }

    @Override
    public void clearGoodsSlot(GameUnit unit, int pos) {
        unitCapabilityGateway.clearGoodsSlot(unit, pos);
    }

    @Override
    public void bindGoodsPassiveUniqueId(GameUnit unit, int passiveSkillId, long uniqueId) {
        unitCapabilityGateway.bindGoodsPassiveUniqueId(unit, passiveSkillId, uniqueId);
    }

    @Override
    public long unbindGoodsPassiveUniqueId(GameUnit unit, int passiveSkillId) {
        return unitCapabilityGateway.unbindGoodsPassiveUniqueId(unit, passiveSkillId);
    }

    @Override
    public void resetGoodsStateAt(GameUnit unit, int pos) {
        unitCapabilityGateway.resetGoodsStateAt(unit, pos);
    }

    @Override
    public void swapGoodsSlots(GameUnit unit, int fromPos, int toPos) {
        unitCapabilityGateway.swapGoodsSlots(unit, fromPos, toPos);
    }

    @Override
    public void resetFuryOnEnterBattle(GameUnit unit) {
        unitCapabilityGateway.resetFuryOnEnterBattle(unit);
    }

    @Override
    public boolean tryEnterFuryRunState(GameUnit unit) {
        return unitCapabilityGateway.tryEnterFuryRunState(unit);
    }

    @Override
    public boolean tryEnterFuryRunState(GameUnit unit, long currentTime) {
        return unitCapabilityGateway.tryEnterFuryRunState(unit, currentTime);
    }

    @Override
    public boolean checkFuryRunTimeout(GameUnit unit, long currentTime) {
        return unitCapabilityGateway.checkFuryRunTimeout(unit, currentTime);
    }

    @Override
    public void demoteRobotAi(GameUnit unit) {
        unitCapabilityGateway.demoteRobotAi(unit);
    }

    @Override
    public HeroRobotAiState ensureRobotAi(GameUnit unit) {
        return unitCapabilityGateway.ensureRobotAi(unit);
    }

    @Override
    public void clearHoldNpcState(GameUnit unit) {
        unitCapabilityGateway.clearHoldNpcState(unit);
    }

    @Override
    public void applyOccupyPathMoveIfNeeded(GameUnit unit) {
        unitCapabilityGateway.applyOccupyPathMoveIfNeeded(unit);
    }

    @Override
    public void onDeath(GameUnit unit) {
        unitCapabilityGateway.onDeath(unit);
    }

    @Override
    public NpcAiKind resolveAiKind(GameUnit unit) {
        return unitCapabilityGateway.resolveAiKind(unit);
    }

    @Override
    public void enableAI(GameUnit unit) {
        unitCapabilityGateway.enableAI(unit);
    }

    @Override
    public void disableAI(GameUnit unit) {
        unitCapabilityGateway.disableAI(unit);
    }

    Boolean runAddPlayerSync(long playerId, String playerName) {
        return playerMembershipService.addPlayer(battleId,
            lifecycleCoordinator.getBattleState(), playerId, playerName);
    }

    Boolean runRemovePlayerSync(long playerId) {
        return playerMembershipService.removePlayer(battleId, playerId);
    }
}
