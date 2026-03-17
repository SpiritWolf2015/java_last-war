package com.gzc.just.play.last.war.sceneserver.battle.manager;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.effect.BattleEffectManager;
import com.gzc.just.play.last.war.sceneserver.config.AltarBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;

import com.gzc.just.play.last.war.sceneserver.config.GuideBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.effect.StatusEffectManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;


import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillManager;


import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitListener;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffectFactory;
import com.gzc.just.play.last.war.sceneserver.skill.SkillManager;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.battle.util.BattleMath;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.battle.system.ActionStateSyncSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.GuideBattleEventRule;
import com.gzc.just.play.last.war.sceneserver.battle.system.MovementSyncSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillStateSyncSystem;


import com.gzc.just.play.last.war.sceneserver.battle.system.RobotAiSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;
import com.gzc.just.play.last.war.sceneserver.battle.world.HeroRuntime;
import com.gzc.just.play.last.war.sceneserver.battle.world.PlayerRegistry;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;
import com.google.protobuf.Message;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.List;
import java.util.ArrayList;
import java.util.Random;
import java.util.function.BiPredicate;





/**
 * 战斗会话类，封装一个战斗的游戏逻辑处理
 * 每个战斗会话对应一个虚拟线程
 */
public class BattleSession {

    /** 战斗消息处理器，运行在战斗虚拟线程内 */
    @FunctionalInterface
    public interface BattleMessageProcessor {
        void process(long playerId, int messageId, byte[] messageBytes, ChannelHandlerContext ctx) throws Exception;
    }

    /**
     * 战斗出站广播（GS->GC），由外部（EnhancedBattleSessionManager）注入。
     * 用于 tick 内的移动同步/技能等事件广播。
     */
    @FunctionalInterface
    public interface BattleOutbound {
        void broadcast(long battleId, Message msg, int otherMsgId);
    }

    /**
     * 单播回包（GS->GC），用于视野增量（Appear/Disappear）等“定向发送”。
     */
    @FunctionalInterface
    public interface BattleUnicastOutbound {
        boolean sendToUser(long guid, int otherMsgId, byte[] payload);
    }


    private static final Logger logger = LoggerFactory.getLogger(BattleSession.class);

    private static final GridNavMap DEFAULT_NAV_MAP = GridNavMap.createDefaultBattleMap();
    
    private final long battleId;
    private final String battleName;

    /** battle 地图 ID（用于导航网格/机器人路径等按地图配置的逻辑）。 */
    private volatile Integer mapId;

    private volatile Thread processingThread;

    private final AtomicBoolean running;
    private final AtomicBoolean started;

    /** battle 使用的导航网格（按 mapId 绑定）。 */
    private volatile GridNavMap navMap;

    /**
     * battle 内统一随机源（用于暴击/闪避/概率触发等）。
     * <p>
     * 对齐 C++：默认 seed 使用 time(NULL) 的秒级时间；测试/调试可通过 {@link #setRandomSeed(long)} 覆盖。
     */
    private final Random rng;


    /** 记录 seed 便于日志与回放。 */
    private volatile long randomSeed;

    /**
     * 对齐 C++ `CSSBattle::CheckObjCanBeHurt`：受击合法性检查（新手引导等特殊 battle 会用到）。
     * <p>
     * 默认为 null（允许受击）；若设置，则由该 checker 决定目标是否可受击。
     */
    private volatile BiPredicate<GameUnit, GameUnit> objCanBeHurtChecker;

    /** 引导战斗事件规则（对齐 C++ `CSSGuideBattle::CheckObjCanBeHurt` 的脚本化阶段开关）。 */
    private volatile GuideBattleEventRule guideBattleEventRule;

    /** Guide 出兵状态（对齐 C++ `m_CurtBornSolder`）。key=stepId。 */
    private final ConcurrentHashMap<Integer, GuideBornSoldierState> guideBornSoldierStates = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Integer, AltarBornSoldierState> altarBornSoldierStates = new ConcurrentHashMap<>();

    /**
     * 通用野怪出生统计（对齐 C++ `CSSVMBornMgr::m_CurtMonsterInfo`）。
     * key=pointId, value=当前点位存活怪类型 + 下一次出生时刻配置。
     */
    private final ConcurrentHashMap<Integer, WildMonsterBornInfo> wildMonsterBornInfos = new ConcurrentHashMap<>();

    /** 通用野怪刷新点（对齐 C++ `GetWildMonsterCfg` 的运行态）。key=pointId。 */
    private final ConcurrentHashMap<Integer, CommonWildMonsterSpawnPoint> commonWildMonsterSpawnPoints = new ConcurrentHashMap<>();

    /** 野怪等级刷新延迟（对齐 C++ `m_WMLevelDelayTimeCfg`）。key=level。 */
    private final ConcurrentHashMap<Integer, Long> commonWildMonsterLevelDelayUntilMillis = new ConcurrentHashMap<>();

    private static final class GuideBornSoldierState {
        private final GuideBornNpcConfigManager.GuideBornNpcCfg cfg;
        private int cursor;
        private long nextBornTimeMillis;

        private GuideBornSoldierState(GuideBornNpcConfigManager.GuideBornNpcCfg cfg, long nowMillis) {
            this.cfg = cfg;
            this.cursor = 0;
            this.nextBornTimeMillis = nowMillis;
        }
    }

    private static final class AltarBornSoldierState {
        private final int altarId;
        private final AltarBornNpcConfigManager.AltarBornNpcCfg cfg;
        private int monsterTypeId;
        private int campId;
        private long ownerHeroObjGuid;
        private long nextBornTimeMillis;
        private int aliveBornNum;

        private AltarBornSoldierState(int altarId,
                                      AltarBornNpcConfigManager.AltarBornNpcCfg cfg,
                                      int monsterTypeId,
                                      int campId,
                                      long nextBornTimeMillis) {

            this.altarId = altarId;
            this.cfg = cfg;
            this.monsterTypeId = monsterTypeId;
            this.campId = campId;
            this.nextBornTimeMillis = nextBornTimeMillis;

            this.aliveBornNum = 0;
        }
    }

    private static final class WildMonsterBornInfo {
        private long nextBornTimeCfgMillis;
        private long nextBornTimeMillis;
        private final java.util.Set<Integer> aliveMonsterTypeIds = new java.util.HashSet<>();
    }

    private static final class CommonWildMonsterSpawnPoint {
        private final int pointId;
        private final int level;
        private final List<Integer> npcTypeIds;
        private final int num;
        private final boolean random;
        private final Position bornPos;
        private final Vector3 bornDir;
        private final long refreshTimeMillis;

        private CommonWildMonsterSpawnPoint(int pointId, int level, List<Integer> npcTypeIds, int num, boolean random,
                                            Position bornPos, Vector3 bornDir, long refreshTimeMillis) {
            this.pointId = pointId;
            this.level = level;
            this.npcTypeIds = npcTypeIds;
            this.num = num;
            this.random = random;
            this.bornPos = bornPos;
            this.bornDir = bornDir;
            this.refreshTimeMillis = refreshTimeMillis;
        }
    }





    /**

     * Battle 输入箱：承接外部线程投递的消息与命令。
     * 真正执行发生在 battle 虚拟线程的 tick 中。
     */

    private final BattleInbox inbox = new BattleInbox();
    
    // 战斗参与者列表
    private final ConcurrentHashMap<Long, BattlePlayer> players = new ConcurrentHashMap<>();

    /** 玩家/英雄/锁定目标等索引。 */
    private final PlayerRegistry playerRegistry = new PlayerRegistry();

    /** 英雄 objguid -> 运行时状态（位置/朝向等）。 */
    private final ConcurrentHashMap<Long, HeroRuntime> heroRuntimes = new ConcurrentHashMap<>();


    /** 战斗世界对象注册表（units + 关联 manager + unit->session 反查）。 */
    private final UnitRegistry unitRegistry = new UnitRegistry(this);

    /** 召唤物 objguid 生成器（低 32 位使用高位标记避免与英雄 idx 冲突）。 */
    private final AtomicLong summonObjGuidSeq = new AtomicLong(0);

    /** 对齐 C++ battle->GetUniqueEffectID()：战斗内效果实例 ID 生成器。 */
    private final AtomicLong uniqueEffectIdSeq = new AtomicLong(0);

    /** 战斗内系统：效果调度器（EffectMgr）。 */
    private final BattleEffectManager effectManager = new BattleEffectManager(this);

    /** 战斗内系统：被动技能管理器（对齐 C++ CSSPassiveSkillMgr）。 */
    private final PassiveSkillManager passiveSkillManager = new PassiveSkillManager(this);


    /** 战斗内系统：机器人 AI 行为树 tick。 */

    private final RobotAiSystem robotAiSystem = new RobotAiSystem(this);


    
    // 战斗状态
    private volatile BattleState battleState = BattleState.PREPARING;

    // 消息处理器
    private volatile BattleMessageProcessor battleMessageProcessor;

    // 出站广播（GS->GC），用于 tick 内同步
    private volatile BattleOutbound battleOutbound;

    // 单播回包（GS->GC），用于视野增量等定向同步
    private volatile BattleUnicastOutbound battleUnicastOutbound;

    /** 战斗内系统：AOI/视野增量。 */
    private final SightSystem sightSystem = new SightSystem(this);

    /** 战斗内系统：动作状态同步（Dead/Reliving 等）。 */
    private final ActionStateSyncSystem actionStateSyncSystem = new ActionStateSyncSystem(this, sightSystem);

    /** 战斗内系统：技能态同步（Prepare/Releasing/Using/Lasting）。 */
    private final SkillStateSyncSystem skillStateSyncSystem = new SkillStateSyncSystem(this, sightSystem);

    /** 战斗内系统：移动同步。 */
    private final MovementSyncSystem movementSyncSystem = new MovementSyncSystem(this, sightSystem);



    // 战斗创建时间

    private final long creationTime = System.currentTimeMillis();
    
    // 战斗最大玩家数
    private final int maxPlayers = 10; // 默认最大玩家数为10
    
    // 战斗ID生成器
    private static final AtomicLong battleIdGenerator = new AtomicLong(1000);
    
    /**
     * 战斗消息上下文
     */
    public static class BattleMessageContext {
        private final long playerId;
        private final int messageId;
        private final byte[] messageBytes;
        private final long timestamp;
        private final ChannelHandlerContext ctx;
        
        public BattleMessageContext(long playerId, int messageId, byte[] messageBytes, ChannelHandlerContext ctx) {
            this.playerId = playerId;
            this.messageId = messageId;
            this.messageBytes = messageBytes;
            this.timestamp = System.currentTimeMillis();
            this.ctx = ctx;
        }
        
        public long getPlayerId() {
            return playerId;
        }
        
        public int getMessageId() {
            return messageId;
        }
        
        public byte[] getMessageBytes() {
            return messageBytes;
        }
        
        public long getTimestamp() {
            return timestamp;
        }

        public ChannelHandlerContext getCtx() {
            return ctx;
        }
    }

    
    /**
     * 战斗参与者信息
     */
    public static class BattlePlayer {
        private final long playerId;
        private final String playerName;
        private final long joinTime;
        private volatile boolean ready = false;
        
        public BattlePlayer(long playerId, String playerName) {
            this.playerId = playerId;
            this.playerName = playerName;
            this.joinTime = System.currentTimeMillis();
        }
        
        public long getPlayerId() {
            return playerId;
        }
        
        public String getPlayerName() {
            return playerName;
        }
        
        public long getJoinTime() {
            return joinTime;
        }
        
        public boolean isReady() {
            return ready;
        }
        
        public void setReady(boolean ready) {
            this.ready = ready;
        }
    }



    
    /**
     * 战斗状态枚举
     */
    public enum BattleState {
        PREPARING,    // 准备中
        IN_PROGRESS,  // 进行中
        PAUSED,       // 暂停中
        FINISHED,     // 已结束
        ABORTED       // 已中止
    }
    
    /**
     * 构造函数
     * @param battleId 战斗ID
     * @param battleName 战斗名称
     */
    public BattleSession(long battleId, String battleName) {
        this.battleId = battleId;
        this.battleName = battleName;
        this.running = new AtomicBoolean(false);
        this.started = new AtomicBoolean(false);
        this.processingThread = null;

        // 对齐 C++：每场 battle 的 RNG seed = time(NULL)（秒级）。
        long seed = System.currentTimeMillis() / 1000L;
        if (seed <= 0L) {
            seed = 1L;
        }
        this.randomSeed = seed;
        this.rng = new Random(seed);
    }



    /**
     * 启动战斗会话
     */
    public void start() {
        // 避免构造期启动导致 running 竞态（线程先跑/先退出）。
        if (!started.compareAndSet(false, true)) {
            logger.warn("Battle session already started: {} ({})", battleId, battleName);
            return;
        }

        running.set(true);
        battleState = BattleState.PREPARING;

        // 创建并启动专用的虚拟线程
        this.processingThread = Thread.ofVirtual()
                .name("BattleSession-" + battleId)
                .start(this::processBattleLogicLoop);

        logger.info("Started battle session: {} ({}) in thread: {}", 
                   battleId, battleName, Thread.currentThread().getName());
    }
    
    /**
     * 停止战斗会话。
     * <p>
     * 强 A 形态：停止请求也应通过 battle 线程收口；外部线程负责发起请求并等待线程退出。
     */
    public void stop() {
        // 外部线程：投递 stop 命令到 battle 线程，然后等待 battle 线程退出。
        if (shouldEnqueueToBattleThread()) {
            submitCommand(BattleSession::stopInBattleThread);

            Thread t = processingThread;
            if (t != null && t.isAlive() && t != Thread.currentThread()) {
                try {
                    t.join(2000); // 最多等待2秒
                } catch (InterruptedException e) {
                    logger.warn("Interrupted while waiting for battle thread to stop: {}", battleId, e);
                    Thread.currentThread().interrupt();
                }
            }

            logger.info("Stopped battle session: {} ({})", battleId, battleName);
            return;
        }

        // battle 线程/未启动线程：直接执行停止逻辑
        stopInBattleThread();

        Thread t = processingThread;
        if (t != null && t.isAlive() && t != Thread.currentThread()) {
            try {
                t.join(2000); // 最多等待2秒
            } catch (InterruptedException e) {
                logger.warn("Interrupted while waiting for battle thread to stop: {}", battleId, e);
                Thread.currentThread().interrupt();
            }
        }

        logger.info("Stopped battle session: {} ({})", battleId, battleName);
    }

    /**
     * 真正执行“停止”的逻辑：必须在 battle 线程内执行（禁止 join 自己）。
     */
    private void stopInBattleThread() {
        running.set(false);
        battleState = BattleState.FINISHED;

        // 清理 unit->session 映射，避免长时间占用。
        unitRegistry.clearUnitToSessionBindings();
    }
    
    /**
     * 添加玩家到战斗
     * @param playerId 玩家ID
     * @param playerName 玩家名称
     * @return 是否成功添加
     */
    public boolean addPlayer(long playerId, String playerName) {
        // 强 A 形态：任何 battle 写操作都应收口到 battle 线程。
        if (shouldEnqueueToBattleThread()) {
            return submitCommand(s -> s.addPlayer(playerId, playerName));
        }

        if (battleState != BattleState.PREPARING) {
            logger.warn("Cannot add player {} to battle {} that is not in PREPARING state",
                    playerName, battleId);
            return false;
        }

        if (players.containsKey(playerId)) {
            logger.warn("Player {} already exists in battle {}", playerName, battleId);
            return false;
        }

        BattlePlayer player = new BattlePlayer(playerId, playerName);
        players.put(playerId, player);

        logger.info("Added player {} to battle {}", playerName, battleId);
        return true;
    }
    
    /**
     * 从战斗中移除玩家
     * @param playerId 玩家ID
     * @return 是否成功移除
     */
    public boolean removePlayer(long playerId) {
        // 强 A 形态：任何 battle 写操作都应收口到 battle 线程。
        if (shouldEnqueueToBattleThread()) {
            return submitCommand(s -> s.removePlayer(playerId));
        }

        BattlePlayer player = players.remove(playerId);

        playerRegistry.removePlayer(playerId);
        sightSystem.onPlayerRemoved(playerId);
        robotAiSystem.onPlayerRemoved(playerId);

        if (player != null) {
            logger.info("Removed player {} from battle {}", player.getPlayerName(), battleId);
            return true;
        }
        return false;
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
        if (!running.get()) {
            logger.warn("Battle {} is not running, ignoring message: {} from player {}", 
                       battleId, messageId, playerId);
            return false;
        }
        
        // 强 A 形态：玩家入场可能通过 command 异步生效（避免外线程直接写 players）。
        // 因此这里不再以 players.containsKey 作为“拒收条件”，仅作为诊断信息。
        if (!players.containsKey(playerId) && logger.isDebugEnabled()) {
            logger.debug("Player {} not yet in battle {} players map, but message accepted: {}",
                    playerId, battleId, messageId);
        }

        // 将消息加入输入箱（battle 线程 tick 内执行）
        BattleInbox.NetMessage message = new BattleInbox.NetMessage(playerId, messageId, messageBytes, ctx);
        inbox.offerMessage(message);

        logger.debug("Submitted message {} from player {} to battle {} queue size: {}",
                messageId, playerId, battleId, inbox.getMessageQueueSize());

        return true;
    }

    /**
     * 提交战斗内命令（用于 battle 外线程的写入操作）。
     */
    public boolean submitCommand(BattleCommand cmd) {
        if (!running.get()) {
            logger.warn("Battle {} is not running, ignoring command", battleId);
            return false;
        }
        return inbox.offerCommand(cmd);
    }

    private boolean isInBattleThread() {
        Thread t = processingThread;
        return t != null && t == Thread.currentThread();
    }

    /**
     * 方案A：当 battle 已启动且当前线程不是 battle 虚拟线程时，写操作应入队到 battle 线程执行。
     */
    private boolean shouldEnqueueToBattleThread() {
        Thread t = processingThread;
        return running.get() && t != null && t != Thread.currentThread();
    }


    /**
     * 开始战斗
     */
    public void startBattle() {
        // 统一到 battle 线程执行（方案A：写入边界）
        if (shouldEnqueueToBattleThread()) {
            submitCommand(s -> s.startBattle());
            return;
        }


        if (players.size() < 2) {
            logger.warn("Cannot start battle {} with less than 2 players", battleId);
            return;
        }

        battleState = BattleState.IN_PROGRESS;
        logger.info("Battle {} ({}) started with {} players", battleId, battleName, players.size());
    }
    
    /**
     * 暂停战斗
     */
    public void pauseBattle() {
        if (battleState == BattleState.IN_PROGRESS) {
            battleState = BattleState.PAUSED;
            logger.info("Battle {} ({}) paused", battleId, battleName);
        }
    }
    
    /**
     * 恢复战斗
     */
    public void resumeBattle() {
        if (battleState == BattleState.PAUSED) {
            battleState = BattleState.IN_PROGRESS;
            logger.info("Battle {} ({}) resumed", battleId, battleName);
        }
    }
    
    private static final long TICK_INTERVAL_MS = 50;
    private static final int MAX_MESSAGES_PER_TICK = 256;
    private static final int MAX_COMMANDS_PER_TICK = 1024;

    private volatile long tickCount = 0;
    private volatile long lastDebugLogMillis = 0;
    private volatile long lastTickMillis = 0;

    /**
     * 处理战斗逻辑的主循环
     * 在专用的虚拟线程中运行
     */
    private void processBattleLogicLoop() {
        logger.info("Started battle logic processing loop for battle: {} ({}) in thread: {}",
                   battleId, battleName, Thread.currentThread().getName());

        long nextTickAt = System.currentTimeMillis();

        try {
            while (running.get() && !Thread.currentThread().isInterrupted()) {
                try {
                    // 1) 每 tick 先处理外部投递的“写入命令”（限制上限，避免饿死 tick）
                    int drainedCmd = 0;
                    while (drainedCmd < MAX_COMMANDS_PER_TICK) {
                        BattleCommand cmd = inbox.pollCommand();
                        if (cmd == null) {
                            break;
                        }
                        try {
                            cmd.execute(this);
                        } catch (Exception e) {
                            logger.error("Error executing battle command: battleId={}", battleId, e);
                        }
                        drainedCmd++;
                    }

                    // 2) 每 tick 再处理输入消息（限制上限，避免被消息饿死 tick）
                    int drainedMsg = 0;
                    while (drainedMsg < MAX_MESSAGES_PER_TICK) {
                        BattleInbox.NetMessage message = inbox.pollMessage();
                        if (message == null) {
                            break;
                        }
                        processBattleMessage(message);
                        drainedMsg++;
                    }

                    // 2) 世界 tick
                    long now = System.currentTimeMillis();
                    if (battleState == BattleState.IN_PROGRESS) {
                        updateBattleState(now);
                    }

                    // 3) 固定步长 sleep
                    nextTickAt += TICK_INTERVAL_MS;
                    long sleepMs = nextTickAt - System.currentTimeMillis();
                    if (sleepMs > 0) {
                        Thread.sleep(sleepMs);
                    } else {
                        // 积压过多时纠偏，避免 nextTickAt 无限漂移
                        nextTickAt = System.currentTimeMillis();
                    }

                } catch (InterruptedException e) {
                    logger.info("Battle {} processing thread interrupted", battleId);
                    break;
                } catch (Exception e) {
                    logger.error("Error in battle {} processing loop", battleId, e);
                }
            }
        } finally {
            // 处理剩余命令与消息（尽力而为）
            while (!inbox.isEmpty()) {
                BattleCommand cmd = inbox.pollCommand();
                if (cmd != null) {
                    try {
                        cmd.execute(this);
                    } catch (Exception e) {
                        logger.error("Error executing remaining battle command: {}", battleId, e);
                    }
                    continue;
                }

                BattleInbox.NetMessage message = inbox.pollMessage();
                if (message != null) {
                    try {
                        processBattleMessage(message);
                    } catch (Exception e) {
                        logger.error("Error processing remaining message in battle: {}", battleId, e);
                    }
                }
            }

            logger.info("Stopped battle logic processing loop for battle: {} ({})", battleId, battleName);
        }
    }

    /**
     * 处理单个战斗消息
     * @param message 消息上下文
     */
    private void processBattleMessage(BattleInbox.NetMessage message) {
        long playerId = message.getPlayerId();
        int messageId = message.getMessageId();
        byte[] messageBytes = message.getMessageBytes();
        ChannelHandlerContext ctx = message.getCtx();

        try {
            if (battleMessageProcessor != null) {
                battleMessageProcessor.process(playerId, messageId, messageBytes, ctx);
            } else {
                logger.error("No battleMessageProcessor set, dropping message {} from player {} in battle {}",
                        messageId, playerId, battleId);
            }
        } catch (Exception e) {
            logger.error("Error processing message {} from player {} in battle {}",
                        messageId, playerId, battleId, e);
        }
    }

    /**
     * 更新战斗状态（tick）
     */
    private void updateBattleState(long nowMillis) {
        tickCount++;

        long deltaMillis;
        if (lastTickMillis <= 0) {
            deltaMillis = 0;
        } else {
            deltaMillis = Math.max(0, nowMillis - lastTickMillis);
        }
        lastTickMillis = nowMillis;

        // 1) 单位心跳（恢复/移动/死亡检查等）
        java.util.ArrayList<Long> autoRemoveObjGuids = new java.util.ArrayList<>();
        for (GameUnit unit : unitRegistry.getAllUnits()) {
            try {
                if (unit == null) {
                    continue;
                }

                // 给单位注入 battle 的导航网格（用于移动阶段静态阻挡预检）。
                unit.setNavMap(getNavMap());

                unit.processHeartbeat(nowMillis, deltaMillis);

                // 1.1) Buff/控制状态心跳（BuffManager/眩晕沉默定身等）
                // 说明：BUFF/DEBUFF/PURIFY 已统一走 BuffManager，因此这里必须驱动它。
                unit.heartBeat(nowMillis, (int) deltaMillis);

                StatusEffectManager effects = unitRegistry.getStatusEffectManager(unit.getObjectId());
                if (effects != null) {
                    effects.updateEffects(nowMillis, deltaMillis);
                }


                // 2) 技能心跳（驱动技能状态机）
                SkillManager sm = unitRegistry.getSkillManager(unit.getObjectId());
                if (sm != null) {
                    sm.heartBeat(nowMillis, (int) deltaMillis);
                }

                // 2.1) 技能态同步（Prepare/Releasing/Using/Lasting）：对齐 C++ SyncState。
                skillStateSyncSystem.syncIfNeeded(unit);


                // 3) 动作状态同步（Dead/Reliving 等）：补齐 C++ SyncState 的关键缺口。
                actionStateSyncSystem.syncIfNeeded(unit);


                // 4) 移动同步（RunningState/FreeState）
                movementSyncSystem.syncIfNeeded(unit, nowMillis);


                // 5) 生命周期：召唤物死亡后自动移除（客户端走 Disappear，彻底闭环）

                if (shouldAutoRemoveUnit(unit, nowMillis)) {
                    autoRemoveObjGuids.add(unit.getObjectId());
                }

            } catch (Exception e) {
                logger.error("[BATTLE_TICK] unit heartbeat failed: battleId={} unitId={}", battleId, unit != null ? unit.getObjectId() : 0, e);
            }
        }

        if (!autoRemoveObjGuids.isEmpty()) {
            for (Long id : autoRemoveObjGuids) {
                if (id != null && id > 0) {
                    unregisterUnit(id, "dead/auto-remove");
                }
            }
        }

        // 4) 被动技能心跳（对齐 C++ CSSPassiveSkillMgr::OnHeartBeat）
        try {
            passiveSkillManager.tick(nowMillis, (int) deltaMillis);
        } catch (Exception e) {
            logger.debug("[BATTLE_PASSIVE] tick failed: battleId={} now={}", battleId, nowMillis, e);
        }

        // 4.1) 被动心跳可能触发 Relive EndAction 等状态切换：补发 SyncState，避免等到下一帧。
        for (GameUnit unit : unitRegistry.getAllUnits()) {
            try {
                actionStateSyncSystem.syncIfNeeded(unit);
            } catch (Exception e) {
                logger.debug("[BATTLE_STATE_SYNC] failed after passive tick: battleId={} unitId={}", battleId, unit != null ? unit.getObjectId() : 0, e);
            }
        }

        // 5) 效果心跳（对齐 C++ CSSEffectMgr::OnHeartBeat）


        // 说明：Skill 仅负责创建效果实例；效果的 begin/update/end 由 battle 级 EffectMgr 统一调度。
        try {
            effectManager.tick(nowMillis, (int) deltaMillis);
        } catch (Exception e) {
            logger.debug("[BATTLE_EFFECT] tick failed: battleId={} now={}", battleId, nowMillis, e);
        }

        // 5.1) 通用野怪刷新（对齐 C++ `CheckWildMonsterBorn/DoWildMonsterBorn` 主干）。
        try {
            processCommonWildMonsterBorn(nowMillis);
        } catch (Exception e) {
            logger.debug("[WILD_BORN] tick failed: battleId={} now={}", battleId, nowMillis, e);
        }

        // 5.2) Guide 可配置出兵（对齐 C++ `CSSGuideBattle::OnBornNPCFunc` 主干）。
        try {
            processGuideBornSoldier(nowMillis);
        } catch (Exception e) {
            logger.debug("[GUIDE_BORN] tick failed: battleId={} now={}", battleId, nowMillis, e);
        }

        // 5.3) 祭坛正式出兵（对齐 C++ `CSSAltarSev + SendMsgWhenAltarBornSolder` 主干）。
        try {
            processAltarBornSoldier(nowMillis);
        } catch (Exception e) {
            logger.debug("[ALTAR_BORN] tick failed: battleId={} now={}", battleId, nowMillis, e);
        }


        // 5) 视野增量（Appear/Disappear）同步


        try {
            sightSystem.tick(nowMillis, playerRegistry.getPlayerToHeroObjGuidMap(), unitRegistry.getUnitsMap());
        } catch (Exception e) {
            logger.debug("[BATTLE_SIGHT] update failed: battleId={}", battleId, e);
        }

        // 5) 机器人 AI：驱动 AI 玩家输入（行为树 -> GCToSS 消息），复用同一套输入执行链路
        try {
            robotAiSystem.tick(nowMillis);
        } catch (Exception e) {
            logger.debug("[BATTLE_AI] tick failed: battleId={} now={}", battleId, nowMillis, e);
        }

        // 6) DEBUG 观测
        if (logger.isDebugEnabled() && (nowMillis - lastDebugLogMillis) >= 5000) {
            lastDebugLogMillis = nowMillis;
            logger.debug("[BATTLE_TICK] battleId={} ticks={} queueSize={} players={} units={}",
                    battleId,
                    tickCount,
                    (inbox.getMessageQueueSize() + inbox.getCommandQueueSize()),
                    players.size(),
                    unitRegistry.getUnitCount());
        }
    }



    
    // ==================== AI 机器人（Hero 行为树） ====================

    public void setPlayerIsAi(long playerGuid, boolean isAi) {
        if (playerGuid <= 0) {
            return;
        }
        if (shouldEnqueueToBattleThread()) {
            submitCommand(s -> s.setPlayerIsAi(playerGuid, isAi));
            return;
        }


        robotAiSystem.setPlayerIsAi(playerGuid, isAi);

    }

    public boolean isPlayerAi(long playerGuid) {
        return robotAiSystem.isPlayerAi(playerGuid);
    }




    // Getters
    public long getBattleId() {
        return battleId;
    }
    
    public String getBattleName() {
        return battleName;
    }
    
    public BattleState getBattleState() {
        return battleState;
    }

    public Integer getMapId() {
        return mapId;
    }

    public void setMapId(Integer mapId) {
        this.mapId = mapId;
    }

    public GridNavMap getNavMap() {
        return navMap != null ? navMap : DEFAULT_NAV_MAP;
    }

    public void setNavMap(GridNavMap navMap) {
        this.navMap = navMap;
    }


    // ==================== battle 级位置/碰撞工具（对齐 C++ MoveMgr/ResetPos/GetAroundFreePos/IfPosImpact） ====================

    /**
     * 动态碰撞默认半径（fallback）。
     * <p>
     * 优先走 {@link com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit#getCollisionRadius()} 的配置覆盖；
     * 仅当探测 objGuid 不存在于 battle（例如测试探测）时才回退该常量。
     */
    private static final double DEFAULT_UNIT_RADIUS = com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit.DEFAULT_UNIT_RADIUS;


    /** 对齐 C++ FindDynamicBlock 的“远距离不计入动态阻挡”策略。 */
    private static final double DYNAMIC_BLOCK_NEAR_RANGE = 500.0;

    /**
     * 静态阻挡判定：世界坐标点是否落在静态阻挡格（或 tri-block 中心近似）上。
     * <p>
     * 注意：这里不做 toCellX/toCellY 的 clamp，越界视为阻挡。
     */
    public boolean isStaticBlockedAt(double worldX, double worldZ) {
        GridNavMap map = getNavMap();
        return map.isStaticBlockedAt(worldX, worldZ);
    }


    /**
     * 动态阻挡判定：把“站立单位”当作圆形阻挡（对齐 C++ FindDynamicBlock）。
     * <p>
     * 注意：该 API 的第三个参数沿用历史命名 `ignoreObjGuid`，但同时也承担“移动者 objGuid”的语义：
     * - 若该 objGuid 存在于 battle 中，则按其 `ImpactType/ImpactGroup/Radius` 决定碰撞规则（对齐 C++ IfPosImpact 的逻辑）。
     * - 若不存在（例如测试探测），则回退为“全碰撞 + 默认半径”的近似。
     */
    public boolean isDynamicBlockedAt(double worldX, double worldZ, long ignoreObjGuid) {
        var units = unitRegistry.getUnitsMap();
        if (units == null || units.isEmpty()) {
            return false;
        }

        GameUnit mover = (ignoreObjGuid > 0) ? unitRegistry.getUnit(ignoreObjGuid) : null;

        GameUnit.ImpactType moverImpactType = mover != null ? mover.getImpactType() : GameUnit.ImpactType.ALL;
        GameUnit.ImpactGroup moverGroup = mover != null ? mover.getImpactGroupId() : GameUnit.ImpactGroup.ALL;
        double moverRadius = mover != null ? mover.getCollisionRadius() : DEFAULT_UNIT_RADIUS;

        if (moverImpactType == GameUnit.ImpactType.NO_IMPACT) {
            return false;
        }

        for (GameUnit u : units.values()) {
            if (u == null) {
                continue;
            }
            long id = u.getObjectId();
            if (id <= 0 || id == ignoreObjGuid) {
                continue;
            }
            if (u.isDead() || !u.ifCanImpact()) {
                continue;
            }
            // 对齐 C++：只把 Stand 的对象当阻挡，moving 的不当阻挡避免互卡。
            if (u.isMoving()) {
                continue;
            }

            // 对齐 C++：Group 碰撞只与“同组 + All组(建筑等)”碰撞；All 碰撞则与所有碰撞体碰撞。
            if (moverImpactType == GameUnit.ImpactType.GROUP) {
                GameUnit.ImpactGroup ug = u.getImpactGroupId();
                if (ug != moverGroup && ug != GameUnit.ImpactGroup.ALL) {
                    continue;
                }
            }

            double dx = u.getPosX() - worldX;
            double dz = u.getPosZ() - worldZ;
            if (Math.abs(dx) > DYNAMIC_BLOCK_NEAR_RANGE || Math.abs(dz) > DYNAMIC_BLOCK_NEAR_RANGE) {
                continue;
            }

            double rr = Math.max(0.0, moverRadius) + Math.max(0.0, u.getCollisionRadius());
            double rr2 = rr * rr;
            if ((dx * dx + dz * dz) <= rr2) {
                return true;
            }
        }

        return false;
    }


    /**
     * 统一入口：当前位置是否“会产生碰撞/不可落点”。
     */
    public boolean ifPosImpact(double worldX, double worldZ, long ignoreObjGuid, boolean checkStatic, boolean checkDynamic) {
        if (checkStatic && isStaticBlockedAt(worldX, worldZ)) {
            return true;
        }
        if (checkDynamic && isDynamicBlockedAt(worldX, worldZ, ignoreObjGuid)) {
            return true;
        }
        return false;
    }

    /**
     * 统一入口：对齐 C++ ResetPos/GetAroundFreePos。
     * <p>
     * 用于出生/复活/瞬移/强制位移结束修正等“安放落点”的统一规则。
     */
    public Position resetPos(Position desired,
                             long ignoreObjGuid,
                             boolean checkStatic,
                             boolean checkDynamic,
                             int maxRadiusCells) {
        if (desired == null) {
            return null;
        }
        if (!ifPosImpact(desired.getX(), desired.getZ(), ignoreObjGuid, checkStatic, checkDynamic)) {
            return desired;
        }
        int radius = Math.max(0, maxRadiusCells);
        Position around = getAroundFreePos(desired, ignoreObjGuid, radius, checkDynamic);
        return around != null ? around : desired;
    }

    public Position resetPos(Position desired, long ignoreObjGuid, boolean checkStatic, boolean checkDynamic) {
        return resetPos(desired, ignoreObjGuid, checkStatic, checkDynamic, 8);
    }

    /**
     * 统一入口：对齐 C++ ResetPos/GetLastFreePosByPath。
     * 给定一段“起点 -> 终点”的移动轨迹，若中途进入阻挡，则回退到最后一个可落点。
     */

    public double[] resetPosByPath(long moverObjGuid,
                                  double startX,
                                  double startZ,
                                  double endX,
                                  double endZ,
                                  boolean checkStatic,
                                  boolean checkDynamic) {
        double[] cur = new double[] {endX, endZ};
        if (checkStatic) {
            cur = adjustMoveByStaticCollision(startX, startZ, cur[0], cur[1]);
        }
        if (checkDynamic) {
            cur = adjustMoveByDynamicCollision(startX, startZ, cur[0], cur[1], moverObjGuid);
        }
        return cur;
    }

    private double[] adjustMoveByStaticCollision(double startX, double startZ, double endX, double endZ) {
        if (isStaticBlockedAt(startX, startZ)) {
            return new double[] {startX, startZ};
        }

        double dx = endX - startX;
        double dz = endZ - startZ;
        double dist2 = dx * dx + dz * dz;
        if (dist2 <= 1e-12) {
            return new double[] {endX, endZ};
        }

        double dist = Math.sqrt(dist2);
        GridNavMap map = getNavMap();
        double cell = Math.max(1e-6, map.getCellSize());
        double step = Math.max(0.1, cell * 0.5);
        int steps = (int) Math.ceil(dist / step);
        if (steps < 1) {
            steps = 1;
        }

        double lastFreeX = startX;
        double lastFreeZ = startZ;

        for (int i = 1; i <= steps; i++) {
            double t = (double) i / (double) steps;
            double x = startX + dx * t;
            double z = startZ + dz * t;

            if (isStaticBlockedAt(x, z)) {
                // 二分逼近最后一个可落点（lastFree 是 free，(x,z) 是 blocked）
                double lo = 0.0;
                double hi = 1.0;
                for (int k = 0; k < 18; k++) {
                    double mid = (lo + hi) * 0.5;
                    double mx = lastFreeX + (x - lastFreeX) * mid;
                    double mz = lastFreeZ + (z - lastFreeZ) * mid;
                    if (isStaticBlockedAt(mx, mz)) {
                        hi = mid;
                    } else {
                        lo = mid;
                    }
                }
                double fx = lastFreeX + (x - lastFreeX) * lo;
                double fz = lastFreeZ + (z - lastFreeZ) * lo;
                return new double[] {fx, fz};
            }

            lastFreeX = x;
            lastFreeZ = z;
        }

        return new double[] {endX, endZ};
    }

    private double[] adjustMoveByDynamicCollision(double startX, double startZ, double endX, double endZ, long moverObjGuid) {
        double dx = endX - startX;
        double dz = endZ - startZ;
        double dist2 = dx * dx + dz * dz;
        if (dist2 <= 1e-12) {
            return new double[] {endX, endZ};
        }

        double dist = Math.sqrt(dist2);
        GridNavMap map = getNavMap();
        double cell = Math.max(1e-6, map.getCellSize());
        double step = Math.max(0.1, cell * 0.5);

        int steps = (int) Math.ceil(dist / step);
        if (steps < 1) {
            steps = 1;
        }

        double lastFreeX = startX;
        double lastFreeZ = startZ;

        for (int i = 1; i <= steps; i++) {
            double t = (double) i / (double) steps;
            double x = startX + dx * t;
            double z = startZ + dz * t;

            if (isDynamicBlockedAt(x, z, moverObjGuid)) {
                // 二分逼近最后一个可落点（lastFree 是 free，(x,z) 是 blocked）
                double lo = 0.0;
                double hi = 1.0;
                for (int k = 0; k < 18; k++) {
                    double mid = (lo + hi) * 0.5;
                    double mx = lastFreeX + (x - lastFreeX) * mid;
                    double mz = lastFreeZ + (z - lastFreeZ) * mid;
                    if (isDynamicBlockedAt(mx, mz, moverObjGuid)) {
                        hi = mid;
                    } else {
                        lo = mid;
                    }
                }
                double fx = lastFreeX + (x - lastFreeX) * lo;
                double fz = lastFreeZ + (z - lastFreeZ) * lo;
                return new double[] {fx, fz};
            }

            lastFreeX = x;
            lastFreeZ = z;
        }

        return new double[] {endX, endZ};
    }

    /**
     * 统一入口：对齐 C++ GetAroundFreePos。
     * 给定目标位置，若该格不可落点，则在附近 ring 内搜索最近可落点。
     */
    public Position getAroundFreePos(Position desired, long ignoreObjGuid, int maxRadiusCells, boolean checkDynamic) {
        if (desired == null) {
            return null;
        }

        GridNavMap map = getNavMap();
        double cell = Math.max(1e-6, map.getCellSize());

        int tx = (int) Math.floor((desired.getX() - map.getOriginX()) / cell);
        int ty = (int) Math.floor((desired.getZ() - map.getOriginZ()) / cell);

        // 越界点：把搜索锚点夹到边界内。
        int baseX = Math.max(0, Math.min(map.getWidth() - 1, tx));
        int baseY = Math.max(0, Math.min(map.getHeight() - 1, ty));

        // 先尝试“同格内找可落点”（对齐 C++ tri-block 半格精确性：可能只需要在同一格内挪一点）。
        Position baseCandidate = pickFreePosInCell(map, baseX, baseY, desired, ignoreObjGuid, checkDynamic);
        if (baseCandidate != null) {
            return baseCandidate;
        }

        if (maxRadiusCells < 0) {
            maxRadiusCells = 0;
        }

        Position best = null;
        double bestD2 = Double.MAX_VALUE;

        for (int r = 1; r <= maxRadiusCells; r++) {
            boolean foundInRing = false;

            for (int dx = -r; dx <= r; dx++) {
                for (int dy = -r; dy <= r; dy++) {
                    if (Math.abs(dx) != r && Math.abs(dy) != r) {
                        continue; // 只扫 ring 边缘
                    }
                    int cx = baseX + dx;
                    int cy = baseY + dy;
                    if (!map.isInside(cx, cy)) {
                        continue;
                    }
                    // 整格静态阻挡直接跳过；tri-block 不跳过（半格可能可走）。
                    if (map.isSquareBlocked(cx, cy)) {
                        continue;
                    }

                    Position cand = pickFreePosInCell(map, cx, cy, desired, ignoreObjGuid, checkDynamic);
                    if (cand == null) {
                        continue;
                    }

                    foundInRing = true;
                    double ddx = cand.getX() - desired.getX();
                    double ddz = cand.getZ() - desired.getZ();
                    double d2 = ddx * ddx + ddz * ddz;
                    if (d2 < bestD2) {
                        bestD2 = d2;
                        best = cand;
                    }
                }
            }

            if (foundInRing && best != null) {
                break;
            }
        }

        return best != null ? best : desired;
    }

    /**
     * 在指定 cell 内挑一个“尽量接近 desired 的可落点”。
     * <p>
     * 用于对齐 C++ tri-block 精确性：同一格内可能只有半格被阻挡。
     */
    private Position pickFreePosInCell(GridNavMap map,
                                      int cellX,
                                      int cellY,
                                      Position desired,
                                      long ignoreObjGuid,
                                      boolean checkDynamic) {
        if (map == null || desired == null) {
            return null;
        }
        if (!map.isInside(cellX, cellY)) {
            return null;
        }
        if (map.isSquareBlocked(cellX, cellY)) {
            return null;
        }

        double cellSize = map.getCellSize();
        double left = map.getOriginX() + cellX * cellSize;
        double bottom = map.getOriginZ() + cellY * cellSize;
        double eps = Math.max(1e-6, cellSize * 0.02);

        // 优先考虑：desired 投影到该格范围内的点（越界时 clamp）。
        double desiredX = desired.getX();
        double desiredZ = desired.getZ();
        double projX = clamp(desiredX, left + eps, left + cellSize - eps);
        double projZ = clamp(desiredZ, bottom + eps, bottom + cellSize - eps);

        // 采样点（比例落点）：
        // - 0.5：中心点
        // - 0.25/0.75：规避 tri-block 的半格斜角阻挡
        double[] sampleRatios = new double[] {0.5, 0.25, 0.75};

        Position best = null;
        double bestD2 = Double.MAX_VALUE;

        // 1) desired 投影点
        best = tryPickCandidate(projX, projZ, desired, ignoreObjGuid, checkDynamic, best, bestD2);
        if (best != null) {
            double ddx = best.getX() - desiredX;
            double ddz = best.getZ() - desiredZ;
            bestD2 = ddx * ddx + ddz * ddz;
            if (bestD2 <= 1e-12) {
                return best;
            }
        }

        // 2) 采样网格点
        for (double rx : sampleRatios) {
            for (double rz : sampleRatios) {
                double wx = left + rx * cellSize;
                double wz = bottom + rz * cellSize;
                Position next = tryPickCandidate(wx, wz, desired, ignoreObjGuid, checkDynamic, best, bestD2);
                if (next != null) {
                    double ddx = next.getX() - desiredX;
                    double ddz = next.getZ() - desiredZ;
                    double d2 = ddx * ddx + ddz * ddz;
                    if (d2 < bestD2) {
                        bestD2 = d2;
                        best = next;
                    }
                }
            }
        }

        return best;
    }

    private Position tryPickCandidate(double wx,
                                     double wz,
                                     Position desired,
                                     long ignoreObjGuid,
                                     boolean checkDynamic,
                                     Position currentBest,
                                     double currentBestD2) {
        // 统一用 ifPosImpact 做判定（静态：含 tri-block；动态：含碰撞组规则）。
        if (ifPosImpact(wx, wz, ignoreObjGuid, true, checkDynamic)) {
            return null;
        }

        Position cand = new Position(wx, desired.getY(), wz);
        if (currentBest == null) {
            return cand;
        }

        double ddx = wx - desired.getX();
        double ddz = wz - desired.getZ();
        double d2 = ddx * ddx + ddz * ddz;
        return (d2 < currentBestD2) ? cand : null;
    }

    private static double clamp(double v, double lo, double hi) {
        if (v < lo) {
            return lo;
        }
        if (v > hi) {
            return hi;
        }
        return v;
    }


    // ==================== ForceMove 下行协议（对齐 C++ MoveEffect -> GSToGC NotifySkillModelStartForceMove 系列） ====================

    public void notifySkillModelStartForceMove(long guid, int effectId, Position beginPos, Vector3 dir, int speed) {
        if (guid <= 0 || effectId <= 0 || beginPos == null || dir == null) {
            return;
        }
        if (battleUnicastOutbound == null && battleOutbound == null) {
            return;
        }


        int x = (int) Math.round(beginPos.getX());
        int z = (int) Math.round(beginPos.getZ());
        int angle = BattleMath.calcAngleDeg(dir);

        GSToGC.NotifySkillModelStartForceMove msg = GSToGC.NotifySkillModelStartForceMove.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartForceMove)
                .setGuid(guid)
                .setEffectid(effectId)
                .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                .setPod(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
                .setSpeed(speed)
                .build();

        if (sightSystem != null) {
            sightSystem.aoiSendToVisibleWatchers(guid, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartForceMove_VALUE, msg);
        } else if (battleOutbound != null) {
            battleOutbound.broadcast(battleId, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartForceMove_VALUE);
        }

    }

    public void notifySkillModelStartForceMoveStop(long guid, int effectId, Position pos) {
        if (guid <= 0 || effectId <= 0 || pos == null) {
            return;
        }
        if (battleUnicastOutbound == null && battleOutbound == null) {
            return;
        }

        int x = (int) Math.round(pos.getX());
        int z = (int) Math.round(pos.getZ());

        GSToGC.NotifySkillModelStartForceMoveStop msg = GSToGC.NotifySkillModelStartForceMoveStop.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartForceMoveStop)
                .setGuid(guid)
                .setEffectid(effectId)
                .setPos(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
                .build();

        if (sightSystem != null) {
            sightSystem.aoiSendToVisibleWatchers(guid, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartForceMoveStop_VALUE, msg);
        } else if (battleOutbound != null) {
            battleOutbound.broadcast(battleId, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartForceMoveStop_VALUE);
        }

    }

    public void notifySkillModelStartForceMoveTeleport(long guid,
                                                       int effectId,
                                                       Position beginPos,
                                                       Vector3 beginDir,
                                                       Position tarPos) {
        if (guid <= 0 || effectId <= 0 || beginPos == null || tarPos == null) {
            return;
        }
        if (battleUnicastOutbound == null && battleOutbound == null) {
            return;
        }


        int bx = (int) Math.round(beginPos.getX());
        int bz = (int) Math.round(beginPos.getZ());
        int tx = (int) Math.round(tarPos.getX());
        int tz = (int) Math.round(tarPos.getZ());
        int angle = BattleMath.calcAngleDeg(beginDir);

        GSToGC.NotifySkillModelStartForceMoveTeleport msg = GSToGC.NotifySkillModelStartForceMoveTeleport.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartForceMoveTeleport)
                .setGuid(guid)
                .setEffectid(effectId)
                .setBeginpos(GSToGC.Pos.newBuilder().setX(bx).setZ(bz).build())
                .setBegindir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                .setTarpos(GSToGC.Pos.newBuilder().setX(tx).setZ(tz).build())
                .build();

        if (sightSystem != null) {
            sightSystem.aoiSendToVisibleWatchers(guid, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartForceMoveTeleport_VALUE, msg);
        } else if (battleOutbound != null) {
            battleOutbound.broadcast(battleId, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartForceMoveTeleport_VALUE);
        }

    }

    // ==================== 技能效果模型同步（对齐 GSToGC SkillModel* 协议） ====================

    public void notifySkillModelEmit(long guid,
                                     int effectId,
                                     int uniqueId,
                                     Vector3 dir,
                                     long targetGuid,
                                     Position targetPos,
                                     boolean ifAbsorbSkill) {
        if (guid <= 0 || effectId <= 0 || uniqueId <= 0 || dir == null) {
            return;
        }

        int angle = BattleMath.calcAngleDeg(dir);

        GSToGC.EmitSkill.Builder b = GSToGC.EmitSkill.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelEmit)
                .setGuid(guid)
                .setEffectid(effectId)
                .setUniqueid(uniqueId)
                .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                .setIfAbsorbSkill(ifAbsorbSkill);

        if (targetGuid > 0) {
            b.setTarguid(targetGuid);
        }
        if (targetPos != null) {
            b.setTarpos(GSToGC.Pos.newBuilder()
                    .setX((int) Math.round(targetPos.getX()))
                    .setZ((int) Math.round(targetPos.getZ()))
                    .build());
        }

        GSToGC.EmitSkill msg = b.build();

        if (sightSystem != null) {
            sightSystem.aoiSendToVisibleWatchers(guid, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelEmit_VALUE, msg);
        } else if (battleOutbound != null) {
            battleOutbound.broadcast(battleId, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelEmit_VALUE);
        }
    }

    public void notifySkillModelEmitDestroy(long anchorGuid, int uniqueId) {
        if (anchorGuid <= 0 || uniqueId <= 0) {
            return;
        }

        GSToGC.DestroyEmitEffect msg = GSToGC.DestroyEmitEffect.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelEmitDestroy)
                .setUniqueid(uniqueId)
                .build();

        if (sightSystem != null) {
            sightSystem.aoiSendToVisibleWatchers(anchorGuid,
                    GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelEmitDestroy_VALUE,
                    msg);
        } else if (battleOutbound != null) {
            battleOutbound.broadcast(battleId, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelEmitDestroy_VALUE);
        }
    }

    /**
     * 回旋镖飞行道具转向（对齐 C++ `NotifyTurnEmitObjectToGC` / `GSToGC.NotifySkillModelEmitTurn`）。
     * <p>
     * C++ 侧实际只填了 guid + progectid；这里补齐 effectid，便于客户端侧定位资源。
     */
    public void notifySkillModelEmitTurn(long guid, int effectId, int projectileId) {
        if (guid <= 0 || effectId <= 0 || projectileId <= 0) {
            return;
        }

        GSToGC.NotifySkillModelEmitTurn msg = GSToGC.NotifySkillModelEmitTurn.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelEmitTurn)
                .setGuid(guid)
                .setEffectid(effectId)
                .setProgectid(projectileId)
                .build();

        if (sightSystem != null) {
            sightSystem.aoiSendToVisibleWatchers(guid, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelEmitTurn_VALUE, msg);
        } else if (battleOutbound != null) {
            battleOutbound.broadcast(battleId, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelEmitTurn_VALUE);
        }
    }

    public void notifySkillModelHitTarget(long casterGuid, int effectId, long targetGuid) {
        if (casterGuid <= 0 || effectId <= 0 || targetGuid <= 0) {
            return;
        }

        GSToGC.HitTar msg = GSToGC.HitTar.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelHitTarget)
                .setGuid(casterGuid)
                .setEffectid(effectId)
                .setTarguid(targetGuid)
                .build();

        long anchor = targetGuid;
        if (sightSystem != null) {
            sightSystem.aoiSendToVisibleWatchers(anchor, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelHitTarget_VALUE, msg);
        } else if (battleOutbound != null) {
            battleOutbound.broadcast(battleId, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelHitTarget_VALUE);
        }
    }

    public void notifySkillModelRange(long guid, int effectId, int uniqueId, Vector3 dir, Position pos) {
        if (guid <= 0 || effectId <= 0 || uniqueId <= 0) {
            return;
        }

        // 对齐 C++：Range/场域若有表现，应作为“真实可见对象”进入 SightSystem，
        // 这样后来进入视野的 watcher 也能收到 RangeEffect，离开视野也能收到 RangeEnd（不再依赖全体兜底）。
        if (sightSystem != null && pos != null) {
            sightSystem.registerOrUpdateRangeModel(guid, effectId, uniqueId, dir, pos);
            return;
        }

        // fallback：未接入 SightSystem 时，仍按“场域位置”计算 watchers。
        GSToGC.RangeEffect.Builder b = GSToGC.RangeEffect.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRange)
                .setGuid(guid)
                .setEffectid(effectId)
                .setUniqueid(uniqueId);

        if (dir != null) {
            int angle = BattleMath.calcAngleDeg(dir);
            b.setDir(GSToGC.Dir.newBuilder().setAngle(angle).build());
        }
        if (pos != null) {
            b.setPos(GSToGC.Pos.newBuilder()
                    .setX((int) Math.round(pos.getX()))
                    .setZ((int) Math.round(pos.getZ()))
                    .build());
        }

        GSToGC.RangeEffect msg = b.build();

        if (sightSystem != null && getBattleUnicastOutboundInternal() != null && pos != null) {
            java.util.Set<Long> watchers = sightSystem.getWatchersForPosition(pos);
            if (!watchers.isEmpty()) {
                byte[] payload = msg.toByteArray();
                for (Long w : watchers) {
                    if (w == null || w <= 0) {
                        continue;
                    }
                    getBattleUnicastOutboundInternal().sendToUser(w, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRange_VALUE, payload);
                }
                return;
            }
        }

        if (sightSystem != null) {
            sightSystem.aoiSendToVisibleWatchers(guid, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRange_VALUE, msg);
        } else if (battleOutbound != null) {
            battleOutbound.broadcast(battleId, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRange_VALUE);
        }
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
        if (specialGroup <= 0 || guid <= 0 || effectId <= 0 || uniqueId <= 0 || pos == null) {
            return 0L;
        }
        if (sightSystem == null) {
            return 0L;
        }
        return sightSystem.registerOrUpdateSpecialRangeModel(specialGroup, guid, effectId, uniqueId, dir, pos);
    }

    public void notifySkillModelRangeEndInSpecialSight(int specialGroup, long guid, int uniqueId) {
        if (specialGroup <= 0 || guid <= 0 || uniqueId <= 0) {
            return;
        }
        if (sightSystem != null) {
            sightSystem.unregisterSpecialRangeModel(specialGroup, guid, uniqueId);
        }
    }

    public void notifySkillModelRangeEnd(long guid, int uniqueId) {
        notifySkillModelRangeEnd(guid, uniqueId, null);
    }


    public void notifySkillModelRangeEnd(long guid, int uniqueId, Position pos) {
        if (guid <= 0 || uniqueId <= 0) {
            return;
        }

        // 优先走 SightSystem 的精确回收（当前可见 watcher 才收到 RangeEnd）。
        if (sightSystem != null) {
            boolean removed = sightSystem.unregisterRangeModel(guid, uniqueId);
            if (removed) {
                return;
            }
        }

        // fallback：仍保留原有兜底逻辑，避免客户端残留特效。
        GSToGC.RangeEffectEnd msg = GSToGC.RangeEffectEnd.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRangeEnd)
                .setGuid(guid)
                .setUniqueid(uniqueId)
                .build();

        if (getBattleUnicastOutboundInternal() != null) {
            var playerToHero = getPlayerRegistry() != null ? getPlayerRegistry().getPlayerToHeroObjGuidMap() : null;
            if (playerToHero != null && !playerToHero.isEmpty()) {
                byte[] payload = msg.toByteArray();
                for (Long w : playerToHero.keySet()) {
                    if (w == null || w <= 0) {
                        continue;
                    }
                    getBattleUnicastOutboundInternal().sendToUser(w, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRangeEnd_VALUE, payload);
                }
                return;
            }
        }

        if (sightSystem != null) {
            sightSystem.aoiSendToVisibleWatchers(guid, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRangeEnd_VALUE, msg);
        } else if (battleOutbound != null) {
            battleOutbound.broadcast(battleId, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRangeEnd_VALUE);
        }
    }


    public void notifySkillModelLeading(long guid, int effectId, int uniqueId, long targetGuid, int state) {
        notifySkillModelLeadingByAnchor(guid, guid, effectId, uniqueId, targetGuid, state);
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
        if (anchorGuid <= 0 || guid <= 0 || effectId <= 0 || uniqueId <= 0) {
            return;
        }

        GSToGC.NotifySkillModelLeading.Builder b = GSToGC.NotifySkillModelLeading.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading)
                .setGuid(guid)
                .setEffectid(effectId)
                .setUniqueid(uniqueId)
                .setState(state);

        if (targetGuid > 0) {
            b.setTarguid(targetGuid);
        }

        GSToGC.NotifySkillModelLeading msg = b.build();

        if (sightSystem != null) {
            sightSystem.aoiSendToVisibleWatchers(anchorGuid,
                    GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE,
                    msg);
        } else if (battleOutbound != null) {
            battleOutbound.broadcast(battleId, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE);
        }
    }


    public void notifySkillModelSummonEffect(long casterGuid, int effectId, long npcGuid) {
        if (casterGuid <= 0 || effectId <= 0 || npcGuid <= 0) {
            return;
        }

        GSToGC.SummonEffect msg = GSToGC.SummonEffect.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelSummonEffect)
                .setGuid(casterGuid)
                .setEffectid(effectId)
                .setNpcguid(npcGuid)
                .build();

        if (sightSystem != null) {
            sightSystem.aoiSendToVisibleWatchers(casterGuid,
                    GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelSummonEffect_VALUE,
                    msg);
        } else if (battleOutbound != null) {
            battleOutbound.broadcast(battleId, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelSummonEffect_VALUE);
        }
    }

    public void notifySummonLifeTime(long anchorGuid,
                                    long npcGuid,
                                    int lifeTimeMs,
                                    int restTimeMs,
                                    Position pos,
                                    Vector3 dir) {
        if (npcGuid <= 0) {
            return;
        }
        if (lifeTimeMs <= 0) {
            return;
        }
        if (pos == null) {
            return;
        }

        int x = (int) Math.round(pos.getX());
        int z = (int) Math.round(pos.getZ());
        int angle = (dir != null) ? BattleMath.calcAngleDeg(dir) : 0;

        GSToGC.NotifySummonLifeTime msg = GSToGC.NotifySummonLifeTime.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySummonLifeTime)
                .setGuid(npcGuid)
                .setLifetime(lifeTimeMs)
                .setResttime(Math.max(0, restTimeMs))
                .setPos(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
                .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                .build();

        long anchor = anchorGuid > 0 ? anchorGuid : npcGuid;

        if (sightSystem != null) {
            sightSystem.aoiSendToVisibleWatchers(anchor,
                    GSToGC.MsgID.eMsgToGCFromGS_NotifySummonLifeTime_VALUE,
                    msg);
        } else if (battleOutbound != null) {
            battleOutbound.broadcast(battleId, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifySummonLifeTime_VALUE);
        }
    }

    /**
     * 对齐 C++ `SendAltarIco`：把祭坛/建筑当前的“已放兵”图标发给当前可见 watcher。
     */
    public void notifyAltarBSIco(long altarGuid, int objType, int opType) {
        if (altarGuid <= 0 || objType <= 0) {
            return;
        }

        GSToGC.NotifyAltarBSIco msg = GSToGC.NotifyAltarBSIco.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyAltarBSIco)
                .setAltarid((int) Math.max(0L, Math.min(Integer.MAX_VALUE, altarGuid)))
                .setObjtype(Math.max(0, objType))
                .setOptype(Math.max(0, opType))
                .build();

        if (sightSystem != null) {
            sightSystem.aoiSendToVisibleWatchers(altarGuid,
                    GSToGC.MsgID.eMsgToGCFromGS_NotifyAltarBSIco_VALUE,
                    msg);
        } else if (battleOutbound != null) {
            battleOutbound.broadcast(battleId, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifyAltarBSIco_VALUE);
        }
    }

    /**
     * 对齐 C++ `SetHoldNPCState + SendAltarIco` 的最小闭环：更新祭坛建筑 icon 运行态，并向当前 watcher 同步 Add/Del。
     */
    public void updateAltarHeldNpcIcon(long altarGuid, int objType, long ownerGuid, boolean enabled) {
        if (altarGuid <= 0) {
            return;
        }
        if (shouldEnqueueToBattleThread()) {
            submitCommand(s -> s.updateAltarHeldNpcIcon(altarGuid, objType, ownerGuid, enabled));
            return;
        }

        GameUnit unit = unitRegistry.getUnit(altarGuid);
        if (!(unit instanceof NPC)) {
            return;
        }

        NPC npc = (NPC) unit;
        if (!npc.isAltarBuildingForIcon()) {
            return;
        }

        if (enabled) {
            if (objType <= 0 || ownerGuid <= 0) {
                return;
            }
            npc.setHoldNpcState(true, objType, ownerGuid);
            notifyAltarBSIco(altarGuid, objType, ALTAR_ICON_OP_ADD);
            return;
        }

        int typeToSend = objType > 0 ? objType : npc.getHoldNpcObjectType();
        npc.clearHoldNpcState();
        if (typeToSend > 0) {
            notifyAltarBSIco(altarGuid, typeToSend, ALTAR_ICON_OP_DEL);
        }
    }

    public long notifySkillModelStartLink(long guid,

                                          Position beginPos,
                                          long targetGuid,
                                          int effectId,
                                          int uniqueId,
                                          boolean useCasterPosAsStartPoint) {
        if (guid <= 0 || targetGuid <= 0 || effectId <= 0 || uniqueId <= 0) {
            return 0L;
        }

        // 优先走 SightSystem：Link 作为 target 的 child-sight 对象，支持新 watcher 补发 StartLink 与离开视野 StopLink。
        if (sightSystem != null) {
            return sightSystem.registerOrUpdateLinkModel(guid,
                    beginPos,
                    targetGuid,
                    effectId,
                    uniqueId,
                    useCasterPosAsStartPoint);
        }

        // fallback：未接入 SightSystem 时保持旧路由。
        GSToGC.NotifySkillModelStartLink.Builder b = GSToGC.NotifySkillModelStartLink.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartLink)
                .setGuid(guid)
                .setEffectid(effectId)
                .setUniqueid(uniqueId)
                .setTargetguid(targetGuid);

        if (!useCasterPosAsStartPoint && beginPos != null) {
            b.setBeginpos(GSToGC.Pos.newBuilder()
                    .setX((int) Math.round(beginPos.getX()))
                    .setZ((int) Math.round(beginPos.getZ()))
                    .build());
        }

        GSToGC.NotifySkillModelStartLink msg = b.build();

        if (battleOutbound != null) {
            battleOutbound.broadcast(battleId, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartLink_VALUE);
        }
        return 0L;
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
        if (anchorGuid <= 0 || uniqueId <= 0) {
            return;
        }

        // 优先走 SightSystem 的精确回收（当前可见 watcher 才收到 StopLink）。
        if (sightSystem != null) {
            boolean removed = sightSystem.unregisterLinkModel(anchorGuid, uniqueId);
            if (removed) {
                return;
            }
        }

        GSToGC.NotifySkillModelStopLink msg = GSToGC.NotifySkillModelStopLink.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStopLink)
                .setUniqueid(uniqueId)
                .build();

        if (sightSystem != null) {
            sightSystem.aoiSendToVisibleWatchers(anchorGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStopLink_VALUE, msg);
        } else if (battleOutbound != null) {
            battleOutbound.broadcast(battleId, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStopLink_VALUE);
        }
    }


    public void notifySkillModelPurification(long guid, long targetGuid, int effectId) {
        if (guid <= 0 || effectId <= 0) {
            return;
        }

        GSToGC.NotifySkillModelPurification.Builder b = GSToGC.NotifySkillModelPurification.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelPurification)
                .setGuid(guid)
                .setEffectid(effectId);

        if (targetGuid > 0) {
            b.setTargetguid(targetGuid);
        }

        GSToGC.NotifySkillModelPurification msg = b.build();

        if (sightSystem != null) {
            sightSystem.aoiSendToVisibleWatchers(guid, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelPurification_VALUE, msg);
        } else if (battleOutbound != null) {
            battleOutbound.broadcast(battleId, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelPurification_VALUE);
        }
    }

    public void notifyPassitiveSkillRelease(long guid, int passiveSkillId, int timeLeftMillis) {
        if (guid <= 0 || passiveSkillId <= 0) {
            return;
        }
        if (battleUnicastOutbound == null && battleOutbound == null) {
            return;
        }

        GSToGC.NotifyPassitiveSkillRelease msg = GSToGC.NotifyPassitiveSkillRelease.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyPassitiveSkillRelease)
                .setGuid(guid)
                .setSkillid(passiveSkillId)
                .setTimeLeft(Math.max(0, timeLeftMillis))
                .build();

        if (sightSystem != null) {
            sightSystem.aoiSendToVisibleWatchers(guid, GSToGC.MsgID.eMsgToGCFromGS_NotifyPassitiveSkillRelease_VALUE, msg);
        } else if (battleOutbound != null) {
            battleOutbound.broadcast(battleId, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifyPassitiveSkillRelease_VALUE);
        }
    }

    public void notifyCurCp(long targetGuid, int personCp, int teamCp) {
        if (targetGuid <= 0) {
            return;
        }
        if (battleUnicastOutbound == null && battleOutbound == null) {
            return;
        }

        GSToGC.CurCP msg = GSToGC.CurCP.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyCurCP)
                .setTargetguid(targetGuid)
                .setPersonCp(Math.max(0, personCp))
                .setTeamCp(Math.max(0, teamCp))
                .build();

        if (sightSystem != null) {
            sightSystem.aoiSendToVisibleWatchers(targetGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifyCurCP_VALUE, msg);
        } else if (battleOutbound != null) {
            battleOutbound.broadcast(battleId, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifyCurCP_VALUE);
        }
    }

    public void setBattleMessageProcessor(BattleMessageProcessor battleMessageProcessor) {





        this.battleMessageProcessor = battleMessageProcessor;
    }

    public void setBattleOutbound(BattleOutbound battleOutbound) {
        this.battleOutbound = battleOutbound;
    }

    public void setBattleUnicastOutbound(BattleUnicastOutbound battleUnicastOutbound) {
        this.battleUnicastOutbound = battleUnicastOutbound;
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
        if (watcherGuid <= 0 || battleUnicastOutbound == null || !(unit instanceof Hero hero)) {
            return;
        }

        GSToGC.NotifyHeroInfo msg = buildHeroInfoMessage(hero);
        battleUnicastOutbound.sendToUser(
                watcherGuid,
                GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroInfo_VALUE,
                msg.toByteArray());
    }

    public void notifyHeroInfoChanged(long heroObjGuid) {
        if (heroObjGuid <= 0) {
            return;
        }
        GameUnit unit = unitRegistry.getUnit(heroObjGuid);
        if (!(unit instanceof Hero hero)) {
            return;
        }

        GSToGC.NotifyHeroInfo msg = buildHeroInfoMessage(hero);
        if (sightSystem != null) {
            sightSystem.aoiSendToVisibleWatchers(heroObjGuid,
                    GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroInfo_VALUE,
                    msg);
        } else if (battleOutbound != null) {
            battleOutbound.broadcast(battleId, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroInfo_VALUE);
        }
    }

    private GSToGC.NotifyHeroInfo buildHeroInfoMessage(Hero hero) {
        int exp = (int) Math.max(0L, Math.min(Integer.MAX_VALUE, hero.getExperience()));
        return GSToGC.NotifyHeroInfo.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroInfo)
                .setGuid(hero.getObjectId())
                .setLevel(Math.max(0, hero.getLevel()))
                .setExp(exp)
                .setFury(hero.isFuryRunState() ? 1 : 0)
                .setAbsorb1(Math.max(0, hero.getAbsorbMonsterTypeId(0)))
                .setAbsorb2(Math.max(0, hero.getAbsorbMonsterTypeId(1)))
                .build();
    }

    /**
     * 给指定 watcher 补发某个召唤物的当前寿命快照（对齐 C++ `SendSummonLifeMsg` 的附加同步语义）。
     */
    public void sendSummonLifeSnapshotToWatcher(long watcherGuid, GameUnit unit, long nowMillis) {
        if (watcherGuid <= 0 || battleUnicastOutbound == null || unit == null) {
            return;
        }
        if (unit.isHero() || unit.getMasterGuid() <= 0) {
            return;
        }

        int lifeTimeMs = unit.getSummonTotalLifeTimeMs();
        if (lifeTimeMs <= 0) {
            return;
        }

        Position pos = unit.getPosition();
        if (pos == null) {
            return;
        }

        long snapshotNowMillis = nowMillis > 0 ? nowMillis : System.currentTimeMillis();
        int angle = BattleMath.calcAngleDeg(unit.getDirection());
        GSToGC.NotifySummonLifeTime msg = GSToGC.NotifySummonLifeTime.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySummonLifeTime)
                .setGuid(unit.getObjectId())
                .setLifetime(lifeTimeMs)
                .setResttime(unit.getSummonRestLifeTimeMs(snapshotNowMillis))
                .setPos(GSToGC.Pos.newBuilder()
                        .setX((int) Math.round(pos.getX()))
                        .setZ((int) Math.round(pos.getZ()))
                        .build())
                .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                .build();

        battleUnicastOutbound.sendToUser(
                watcherGuid,
                GSToGC.MsgID.eMsgToGCFromGS_NotifySummonLifeTime_VALUE,
                msg.toByteArray());
    }

    /**
     * 给指定 watcher 补发某个祭坛建筑的当前 icon 快照（对齐 C++ `CheckGUnitNPCICO`）。
     */
    public void sendAltarIconSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        if (watcherGuid <= 0 || battleUnicastOutbound == null || !(unit instanceof NPC)) {
            return;
        }

        NPC npc = (NPC) unit;
        if (!npc.isAltarBuildingForIcon() || !npc.hasHoldNpcState()) {
            return;
        }

        GSToGC.NotifyAltarBSIco msg = GSToGC.NotifyAltarBSIco.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyAltarBSIco)
                .setAltarid((int) Math.max(0L, Math.min(Integer.MAX_VALUE, npc.getObjectId())))
                .setObjtype(Math.max(0, npc.getHoldNpcObjectType()))
                .setOptype(ALTAR_ICON_OP_ADD)
                .build();

        battleUnicastOutbound.sendToUser(
                watcherGuid,
                GSToGC.MsgID.eMsgToGCFromGS_NotifyAltarBSIco_VALUE,
                msg.toByteArray());
    }

    /**
     * 给指定 watcher 补发某个对象的“当前动作状态快照”（对齐 C++ watcher 新进入视野时的补发行为）。
     */
    public void sendStateSnapshotToWatcher(long watcherGuid, GameUnit unit) {
        actionStateSyncSystem.sendStateSnapshotToWatcher(watcherGuid, unit);
        skillStateSyncSystem.sendStateSnapshotToWatcher(watcherGuid, unit);
    }





    
    public long getCreationTime() {

        return creationTime;
    }

    
    public long getCreateTime() {
        return creationTime;
    }
    
    public void bindPlayerHeroObjGuid(long playerId, long heroObjGuid) {
        if (playerId == 0) {
            return;
        }
        if (shouldEnqueueToBattleThread()) {
            submitCommand(s -> s.bindPlayerHeroObjGuid(playerId, heroObjGuid));
            return;
        }

        // 允许 heroObjGuid==0：用于 OB/旁观者（没有可控英雄但需要加入 watcher 集合）。
        playerRegistry.bindPlayerHeroObjGuid(playerId, heroObjGuid);
    }


    public Long getPlayerHeroObjGuid(long playerId) {
        return playerRegistry.getPlayerHeroObjGuid(playerId);
    }


    public void initHeroRuntime(long heroObjGuid, int camp, int heroTypeId, int x, int z, int angle) {
        if (heroObjGuid == 0) {
            return;
        }
        if (shouldEnqueueToBattleThread()) {
            submitCommand(s -> s.initHeroRuntime(heroObjGuid, camp, heroTypeId, x, z, angle));
            return;
        }

        heroRuntimes.put(heroObjGuid, new HeroRuntime(heroObjGuid, camp, heroTypeId, x, z, angle));
    }

    public void updateHeroPos(long heroObjGuid, int x, int z, int angle) {
        if (heroObjGuid <= 0) {
            return;
        }
        if (shouldEnqueueToBattleThread()) {
            submitCommand(s -> s.updateHeroPos(heroObjGuid, x, z, angle));
            return;
        }

        HeroRuntime rt = heroRuntimes.get(heroObjGuid);
        if (rt != null) {
            rt.setPos(x, z, angle);
        }
    }

    public HeroRuntime getHeroRuntime(long heroObjGuid) {
        return heroRuntimes.get(heroObjGuid);
    }

    public java.util.Collection<HeroRuntime> getAllHeroRuntimes() {
        return heroRuntimes.values();
    }

    public int getPlayerCount() {
        return players.size();
    }

    // ==================== 战斗世界对象管理（正式开打后） ====================

    /**
     * 召唤物死亡后延迟消失（给客户端留一帧时间处理 HP=0/死亡表现）。
     */
    private static final long SUMMON_DESPAWN_DELAY_MS = 800;

    /** 对齐 C++ `EAltarBornNpcType`：祭坛 icon 添加。 */
    public static final int ALTAR_ICON_OP_ADD = 0;

    /** 对齐 C++ `EAltarBornNpcType`：祭坛 icon 删除。 */
    public static final int ALTAR_ICON_OP_DEL = 1;

    public void registerUnit(GameUnit unit) {

        if (unit == null) {
            return;
        }
        long objGuid = unit.getObjectId();
        if (objGuid <= 0) {
            return;
        }
        // 统一到 battle 线程执行（方案A：写入边界）
        if (shouldEnqueueToBattleThread()) {
            submitCommand(s -> s.registerUnit(unit));
            return;
        }








        // 1) 应用单位配置（碰撞半径/分组/视野等）：用于把硬编码近似升级为配置驱动。
        // 说明：该步骤应发生在 initialize() 之前，以便初始化阶段就拿到正确的碰撞参数。
        com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager.getInstance().applyTo(unit);

        // 2) 召唤物需要“即时入场”：用添加前的快照作为视野初始化种子，避免误判为已可见。
        boolean isSummon = isSummonUnit(unit);
        java.util.Set<Long> visibleSeedSnapshot = isSummon ? unitRegistry.snapshotUnitIds() : null;

        // 3) 注册到战斗世界（附带技能/状态管理器初始化 + unit->session 反查绑定）
        unitRegistry.registerUnit(unit, new UnitBroadcastListener(objGuid));



        // Hero 机器人：如果该 player 标记为 AI，则为其创建行为树并在 tick 内驱动输入。
        robotAiSystem.ensureRobotBehaviorTreeForHeroIfNeeded(unit);

        // 通用 NPC AI：默认挂载 AIController（仅当外部未显式注入）。
        // 对齐 `06-C++AI系统`：避免出现“AIController 写战斗状态的旁路”，统一由 battle tick 驱动。
        if (unit.isNPC() && unit.getAiController() == null) {
            unit.setAiController(com.gzc.just.play.last.war.sceneserver.ai.AIController.createForUnit(unit));
        }




        // 客户端 GOAppear：召唤物出生后，立即向“当前在视野内”的玩家定向发送 Appear。
        if (isSummon) {
            try {
                sightSystem.onSummonAdded(unit, visibleSeedSnapshot, playerRegistry.getPlayerToHeroObjGuidMap(), unitRegistry.getUnitsMap());
            } catch (Exception e) {
                logger.debug("onSummonAdded failed: battleId={} objGuid={}", battleId, objGuid, e);
            }
        }
    }

    /**
     * 注销单位：从战斗世界移除并同步客户端消失。
     *
     * 注意：该方法应在 battle 线程内调用（tick/技能效果）。
     */
    public void unregisterUnit(long objGuid, String reason) {
        if (objGuid <= 0) {
            return;
        }
        // 统一到 battle 线程执行（方案A：写入边界）
        if (shouldEnqueueToBattleThread()) {
            submitCommand(s -> s.unregisterUnit(objGuid, reason));
            return;
        }


        // 1) 先从世界移除（避免后续 tick/技能继续访问）
        GameUnit removed = unitRegistry.unregisterUnit(objGuid);

        // 1.1) 清理该单位挂载的被动技能（避免残留触发）
        try {
            passiveSkillManager.removeAllForOwner(objGuid, System.currentTimeMillis());
        } catch (Exception e) {
            logger.debug("removeAllForOwner failed: battleId={} objGuid={}", battleId, objGuid, e);
        }

        // 2) 清理各种索引/管理器

        movementSyncSystem.onUnitRemoved(objGuid);
        actionStateSyncSystem.onUnitRemoved(objGuid);
        skillStateSyncSystem.onUnitRemoved(objGuid);




        // 清理锁定目标（避免客户端继续锁一个已消失的 objguid）
        playerRegistry.clearLockedTargetsReferencing(objGuid);


        // 3) 同步客户端消失（只对“当前可见”的玩家发送）
        sightSystem.onUnitRemoved(objGuid);


        // 4) 销毁对象（释放监听器/标记 inactive）
        if (removed != null) {
            try {
                removed.destroy();
            } catch (Exception ex) {
                logger.debug("unregisterUnit destroy failed: battleId={} objGuid={} reason={}", battleId, objGuid, reason, ex);
            }
        }

        if (logger.isDebugEnabled()) {
            logger.debug("[BATTLE_WORLD] unregisterUnit: battleId={} objGuid={} reason={} removed={} unitsNow={}",
                    battleId, objGuid, reason, removed != null, unitRegistry.getUnitCount());
        }
    }

    /**
     * 绑定 childSightObject：child 跟随 parent 的可见性变化联动出现/消失。
     *
     * 注意：当前阶段 child 仍复用 GOAppear/Disappear 的 objGuid 语义，
     * 因此 childObjGuid 对应的对象需要能在战斗世界（`UnitRegistry`）中被找到并可序列化。
     */
    public void bindChildSightObject(long parentObjGuid, long childObjGuid) {
        if (parentObjGuid <= 0 || childObjGuid <= 0) {
            return;
        }
        // 统一到 battle 线程执行（方案A：写入边界）
        if (shouldEnqueueToBattleThread()) {
            submitCommand(s -> s.bindChildSightObject(parentObjGuid, childObjGuid));
            return;
        }

        sightSystem.bindChildSightObject(parentObjGuid, childObjGuid, unitRegistry.getUnitsMap());
    }

    public void unbindChildSightObject(long parentObjGuid, long childObjGuid) {
        if (parentObjGuid <= 0 || childObjGuid <= 0) {
            return;
        }
        if (shouldEnqueueToBattleThread()) {
            submitCommand(s -> s.unbindChildSightObject(parentObjGuid, childObjGuid));
            return;
        }

        sightSystem.unbindChildSightObject(parentObjGuid, childObjGuid, unitRegistry.getUnitsMap());
    }


    /**
     * 同步 BuffEffect（对齐 `GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelBufEffect`）。
     * <p>
     * 语义：以 target 为 AOI 锚点，只发送给“当前能看见 target 的 watcher”。
     * <p>
     * state：0=添加/刷新，1=移除（见客户端 `OnNetMsg_NotifySkillModelBuf`）。
     */
    public void notifyBuffEffect(long casterGuid, long targetGuid, int effectId, int uniqueId, int remainMs, int state) {
        if (targetGuid <= 0 || effectId <= 0) {
            return;
        }
        // 统一到 battle 线程执行（方案A：写入边界）
        if (shouldEnqueueToBattleThread()) {
            submitCommand(s -> s.notifyBuffEffect(casterGuid, targetGuid, effectId, uniqueId, remainMs, state));
            return;
        }

        if (battleUnicastOutbound == null && battleOutbound == null) {
            return;
        }

        GSToGC.BuffEffect msg = GSToGC.BuffEffect.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelBufEffect)
                .setGuid(casterGuid)
                .setEffectid(effectId)
                .setUniqueid(uniqueId)
                .setTarguid(targetGuid)
                .setTime(Math.max(0, remainMs))
                .setState(state)
                .build();

        // 优先走 AOI 定向发送；若 AOI 尚未建立，则回退为 battle 内广播。
        if (sightSystem != null) {
            sightSystem.aoiSendToVisibleWatchers(targetGuid,
                    GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelBufEffect_VALUE,
                    msg);
        } else if (battleOutbound != null) {
            battleOutbound.broadcast(battleId, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelBufEffect_VALUE);
        }
    }

    private boolean isSummonUnit(GameUnit unit) {
        if (unit == null) {
            return false;
        }
        if (unit.isHero()) {
            return false;
        }
        // 约定：masterGuid>0 的 NPC/单位视为召唤物
        return unit.getMasterGuid() > 0;
    }

    private boolean shouldAutoRemoveUnit(GameUnit unit, long nowMillis) {
        if (unit == null) {
            return false;
        }
        // 当前阶段：只自动移除召唤物（英雄死亡不消失）
        if (!isSummonUnit(unit)) {
            return false;
        }

        // 对齐 C++：召唤物寿命到期则自动消失。
        long expireAt = unit.getSummonExpireAtMillis();
        if (expireAt > 0 && nowMillis >= expireAt) {
            return true;
        }

        if (unit.isDead()) {
            // 对齐 C++ 回生：处于回生中间态的单位不应被自动移除（否则复活永远不会发生）。
            if (unit.isReliving()) {
                return false;
            }

            long deathAt = unit.getDeathTime();
            if (deathAt <= 0) {
                return true;
            }
            return (nowMillis - deathAt) >= SUMMON_DESPAWN_DELAY_MS;
        }


        // 非正常状态：被 destroy 或失活也直接移除（防止残留占用视野）
        return unit.isDestroyed() || !unit.isActive();
    }



    private void broadcastHpChange(long objGuid, int hp, GSToGC.HPMPChangeReason reason) {
        if (objGuid <= 0) {
            return;
        }
        if (battleUnicastOutbound == null && battleOutbound == null) {
            return;
        }
        GSToGC.HPChange msg = GSToGC.HPChange.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyHPChange)
                .setGuid(objGuid)
                .setHp(hp)
                .setReason(reason != null ? reason : GSToGC.HPMPChangeReason.NormalHurt)
                .build();

        // 对齐 C++：HP/MP 同步应按 AOI 只发给可见 watcher；AOI 不可用时再回退 battle 广播。
        if (sightSystem != null) {
            sightSystem.aoiSendToVisibleWatchers(objGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifyHPChange_VALUE, msg);
        } else if (battleOutbound != null) {
            battleOutbound.broadcast(battleId, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifyHPChange_VALUE);
        }
    }

    private void broadcastMpChange(long objGuid, int mp, GSToGC.HPMPChangeReason reason) {
        if (objGuid <= 0) {
            return;
        }
        if (battleUnicastOutbound == null && battleOutbound == null) {
            return;
        }
        GSToGC.MpChange msg = GSToGC.MpChange.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyMPChange)
                .setGuid(objGuid)
                .setMp(mp)
                .setReason(reason != null ? reason : GSToGC.HPMPChangeReason.SkillConsume)
                .build();

        if (sightSystem != null) {
            sightSystem.aoiSendToVisibleWatchers(objGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifyMPChange_VALUE, msg);
        } else if (battleOutbound != null) {
            battleOutbound.broadcast(battleId, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifyMPChange_VALUE);
        }
    }

    /**
     * 对齐 C++ `CSSGameUnit::ApplyHurt`：暴击时额外广播 `NotifyBlastHurt`（用于客户端表现）。
     */
    public void notifyBlastHurt(long objGuid, int blastHp) {
        if (objGuid <= 0 || blastHp <= 0) {
            return;
        }
        if (battleUnicastOutbound == null && battleOutbound == null) {
            return;
        }

        GSToGC.NotifyBlastHurt msg = GSToGC.NotifyBlastHurt.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBlastHurt)
                .setGuid(objGuid)
                .setBlasthp(blastHp)
                .build();

        if (sightSystem != null) {
            sightSystem.aoiSendToVisibleWatchers(objGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifyBlastHurt_VALUE, msg);
        } else if (battleOutbound != null) {
            battleOutbound.broadcast(battleId, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifyBlastHurt_VALUE);
        }
    }


    private final class UnitBroadcastListener implements GameUnitListener {

        private final long objGuid;

        private UnitBroadcastListener(long objGuid) {
            this.objGuid = objGuid;
        }

        @Override
        public void onDamageTaken(GameUnit unit, int damage) {
            if (unit == null) {
                return;
            }
            broadcastHpChange(objGuid, unit.getCurrentHealth(), unit.getLastHpChangeReason());
        }

        @Override
        public void onHealthRestored(GameUnit unit, int amount) {
            if (unit == null) {
                return;
            }
            broadcastHpChange(objGuid, unit.getCurrentHealth(), unit.getLastHpChangeReason());
        }

        @Override
        public void onManaRestored(GameUnit unit, int amount) {
            if (unit == null) {
                return;
            }
            broadcastMpChange(objGuid, unit.getCurrentMana(), unit.getLastMpChangeReason());
        }

        @Override
        public void onDead(GameUnit unit) {
            if (unit == null) {
                return;
            }
            if (unit.isHero()) {
                GuideBattleEventRule rule = guideBattleEventRule;
                if (rule != null) {
                    rule.onHeroDead(unit.getObjectId());
                }
            } else if (unit instanceof NPC npc) {
                if (npc.getBelongAltar() > 0) {
                    onAltarBornSoldierDead(npc);
                } else if (npc.isAltarBuildingForIcon()) {
                    removeAltarBornSoldierState((int) npc.getObjectId());
                } else if (unit.getObjectType() == GameObjectType.MONSTER) {
                    // 对齐 C++ `DoWildMonsterDead`：清理点位存活怪并刷新下一次出生时间。
                    onWildMonsterDead(npc);
                }
            }

            broadcastHpChange(objGuid, 0, unit.getLastHpChangeReason());
        }




        @Override
        public void onRevived(GameUnit unit) {
            if (unit == null) {
                return;
            }
            broadcastHpChange(objGuid, unit.getCurrentHealth(), unit.getLastHpChangeReason());
            broadcastMpChange(objGuid, unit.getCurrentMana(), unit.getLastMpChangeReason());
        }

        @Override
        public void onMoved(GameUnit unit) {
            // 移动同步由 tick 统一处理
        }

        @Override
        public void onKillAchieved(GameUnit attacker, GameUnit victim) {
            // 当前阶段不需要额外广播
        }
    }

    public static BattleSession getSessionByUnitId(long objGuid) {
        return UnitRegistry.getSessionByUnitId(objGuid);
    }

    /** battle 内统一随机源（用于概率触发/暴击/闪避等）。 */
    public Random getRandom() {
        return rng;
    }

    /**
     * battle 内随机：对齐 C++ rand() 的“随取随用”。
     * <p>
     * 注意：尽量在 battle 线程内调用。
     */
    public int nextRandomInt(int bound) {
        if (bound <= 0) {
            return 0;
        }
        return rng.nextInt(bound);
    }

    public long getRandomSeed() {
        return randomSeed;
    }

    /**
     * 设置受击合法性检查器。
     * <p>
     * 用于对齐 C++ `CSSBattle::CheckObjCanBeHurt` 的可定制规则（例如新手引导限制建筑可受击阶段）。
     */
    public void setObjCanBeHurtChecker(BiPredicate<GameUnit, GameUnit> checker) {
        this.objCanBeHurtChecker = checker;
    }

    /**
     * 启用引导/关卡事件规则（脚本化受击分支）。
     * <p>
     * 对齐 C++ `CSSGuideBattle::CheckObjCanBeHurt`：由战场事件动态改变“可受击目标集合”。
     */
    public GuideBattleEventRule enableGuideBattleEventRule() {
        GuideBattleEventRule rule = this.guideBattleEventRule;
        if (rule == null) {
            synchronized (this) {
                rule = this.guideBattleEventRule;
                if (rule == null) {
                    rule = new GuideBattleEventRule();
                    this.guideBattleEventRule = rule;
                }
            }
        }
        this.objCanBeHurtChecker = rule;
        return rule;
    }

    public GuideBattleEventRule getGuideBattleEventRule() {
        return guideBattleEventRule;
    }

    /**
     * 注册通用野怪刷新点（对齐 C++ `GetWildMonsterCfg` 的运行时入口）。
     */
    public void registerCommonWildMonsterSpawnPoint(int pointId, int level, List<Integer> npcTypeIds,
                                                    int num, boolean random, Position bornPos, Vector3 bornDir,
                                                    long refreshTimeMillis) {
        if (pointId <= 0 || npcTypeIds == null || npcTypeIds.isEmpty()) {
            return;
        }
        if (shouldEnqueueToBattleThread()) {
            submitCommand(s -> s.registerCommonWildMonsterSpawnPoint(pointId, level, npcTypeIds, num, random, bornPos, bornDir, refreshTimeMillis));
            return;
        }
        List<Integer> ids = new ArrayList<>();
        for (Integer id : npcTypeIds) {
            int npcTypeId = id == null ? 0 : Math.max(0, id);
            if (npcTypeId > 0) {
                ids.add(npcTypeId);
            }
        }
        if (ids.isEmpty()) {
            return;
        }
        Position pos = bornPos != null ? new Position(bornPos.getX(), bornPos.getY(), bornPos.getZ()) : new Position(0, 0, 0);
        Vector3 dir = bornDir != null ? new Vector3(bornDir.getX(), bornDir.getY(), bornDir.getZ()) : new Vector3(1, 0, 0);
        CommonWildMonsterSpawnPoint point = new CommonWildMonsterSpawnPoint(
                pointId,
                Math.max(0, level),
                ids,
                Math.max(1, num),
                random,
                pos,
                dir,
                Math.max(0, refreshTimeMillis)
        );
        commonWildMonsterSpawnPoints.put(pointId, point);
    }

    /**
     * 设置通用野怪等级刷新延迟（对齐 C++ `SetWildMonsterDelayBorn`）。
     */
    public void setCommonWildMonsterLevelDelay(int level, long delayMillis) {
        if (level <= 0) {
            return;
        }
        if (shouldEnqueueToBattleThread()) {
            submitCommand(s -> s.setCommonWildMonsterLevelDelay(level, delayMillis));
            return;
        }
        commonWildMonsterLevelDelayUntilMillis.computeIfAbsent(level, k -> System.currentTimeMillis() + Math.max(0, delayMillis));
    }

    private void processCommonWildMonsterBorn(long nowMillis) {
        if (commonWildMonsterSpawnPoints.isEmpty()) {
            return;
        }
        for (CommonWildMonsterSpawnPoint point : commonWildMonsterSpawnPoints.values()) {
            if (point == null) {
                continue;
            }
            if (!isCommonWildMonsterLevelReady(point.level, nowMillis)) {
                continue;
            }
            if (!canWildMonsterSpawn(point.pointId, nowMillis)) {
                continue;
            }
            startCommonWildMonsterBorn(point);
        }
    }

    private boolean isCommonWildMonsterLevelReady(int level, long nowMillis) {
        if (level <= 0) {
            return true;
        }
        Long until = commonWildMonsterLevelDelayUntilMillis.get(level);
        return until == null || nowMillis >= until;
    }

    private void startCommonWildMonsterBorn(CommonWildMonsterSpawnPoint point) {
        if (point == null || point.npcTypeIds == null || point.npcTypeIds.isEmpty()) {
            return;
        }
        int total = Math.max(1, point.num);
        for (int i = 0; i < total; i++) {
            int npcTypeId;
            if (point.random && point.npcTypeIds.size() > 1) {
                npcTypeId = point.npcTypeIds.get(rng.nextInt(point.npcTypeIds.size()));
            } else {
                npcTypeId = point.npcTypeIds.get(0);
            }
            spawnWildMonsterNpc("wild-monster-" + npcTypeId, point.bornPos, point.bornDir, npcTypeId, point.pointId, point.refreshTimeMillis);
        }
    }

    public boolean reportAltarStrawSolder(long playerGuid, int altarId, int monsterTypeId) {
        if (playerGuid <= 0 || altarId <= 0 || monsterTypeId <= 0) {
            return false;
        }
        if (shouldEnqueueToBattleThread()) {
            submitCommand(s -> s.reportAltarStrawSolder(playerGuid, altarId, monsterTypeId));
            return true;
        }

        Long heroObjGuid = playerRegistry.getPlayerHeroObjGuid(playerGuid);
        if (heroObjGuid == null || heroObjGuid <= 0) {
            return false;
        }
        GameUnit heroUnit = unitRegistry.getUnit(heroObjGuid);
        if (!(heroUnit instanceof Hero hero) || hero.isDead()) {
            return false;
        }

        GameUnit altarUnit = unitRegistry.getUnit(altarId);
        if (!(altarUnit instanceof NPC altarNpc) || !altarNpc.isAltarBuildingForIcon()) {
            return false;
        }
        if (GameObjectCamp.isEnemy(altarNpc.getCamp(), hero.getCamp())) {
            return false;
        }

        Integer battleMapId = this.mapId;
        if (battleMapId == null || battleMapId <= 0) {
            return false;
        }
        AltarBornNpcConfigManager.AltarBornNpcCfg cfg = AltarBornNpcConfigManager.getInstance().getConfig(battleMapId, altarId);
        if (cfg == null) {
            return false;
        }

        if (!removeHeroAbsorbByMonsterType(hero, monsterTypeId)) {
            return false;
        }

        long nowMillis = System.currentTimeMillis();
        long firstBornTime = nowMillis + Math.max(0L, AltarBornNpcConfigManager.getInstance().getFirstBornDelayMillis(battleMapId));
        altarBornSoldierStates.compute(altarId, (id, old) -> {
            if (old == null || old.cfg == null) {
                return new AltarBornSoldierState(altarId, cfg, monsterTypeId, hero.getCamp().getCode(), firstBornTime);

            }
            old.monsterTypeId = monsterTypeId;
            old.campId = hero.getCamp().getCode();
            old.ownerHeroObjGuid = heroObjGuid;
            return old;
        });

        altarNpc.setHoldNpcState(true, monsterTypeId, heroObjGuid);
        notifyHeroInfoChanged(heroObjGuid);
        notifyAltarBSIco(altarId, monsterTypeId, ALTAR_ICON_OP_ADD);
        return true;
    }

    private boolean removeHeroAbsorbByMonsterType(Hero hero, int monsterTypeId) {
        if (hero == null || monsterTypeId <= 0) {
            return false;
        }
        boolean removed = false;
        for (int slot = 0; slot < 2; slot++) {
            if (hero.getAbsorbMonsterTypeId(slot) == monsterTypeId) {
                hero.setAbsorbSlot(slot, 0, 0);
                removed = true;
            }
        }
        return removed;
    }

    private void processAltarBornSoldier(long nowMillis) {
        if (altarBornSoldierStates.isEmpty()) {
            return;
        }
        for (AltarBornSoldierState state : altarBornSoldierStates.values()) {
            if (state == null || state.cfg == null || state.monsterTypeId <= 0) {
                continue;
            }
            if (state.nextBornTimeMillis > nowMillis) {
                continue;
            }
            int maxBornNum = state.cfg.maxBornNum();
            if (maxBornNum != -1 && state.aliveBornNum >= maxBornNum) {
                continue;
            }

            for (int i = 0; i < Math.max(1, state.cfg.bornNum()); i++) {
                if (maxBornNum != -1 && state.aliveBornNum >= maxBornNum) {
                    break;
                }
                NPC npc = spawnAltarBornNpc(state);
                if (npc == null) {
                    continue;
                }
                Position effectPos = state.cfg.bornPos() != null ? state.cfg.bornPos() : new Position(npc.getPosX(), npc.getPosY(), npc.getPosZ());
                notifyBornSoler(npc.getObjectId(), state.monsterTypeId, state.campId, effectPos);
                state.nextBornTimeMillis = nowMillis + Math.max(0L, state.cfg.bornSpaceTimeMillis());
                state.aliveBornNum += 1;
            }
        }
    }

    private NPC spawnAltarBornNpc(AltarBornSoldierState state) {
        if (state == null || state.cfg == null || state.monsterTypeId <= 0 || state.altarId <= 0) {
            return null;
        }
        long objGuid = nextSummonObjGuid();
        if (objGuid <= 0) {
            return null;
        }

        Position bornPos = state.cfg.bornPos() != null ? state.cfg.bornPos() : new Position(0, 0, 0);
        Vector3 bornDir = state.cfg.bornDir() != null ? state.cfg.bornDir() : new Vector3(1, 0, -0.1);
        NPC npc = new NPC(
                objGuid,
                state.monsterTypeId,
                "altar-born-" + state.monsterTypeId,
                GameObjectCamp.fromCode(state.campId),
                1000,
                0,
                30,
                10,
                4
        ) {
            @Override
            protected void processAI(long currentTime, long deltaTime) {
            }
        };
        npc.setBelongAltar(state.altarId);
        npc.setOccupyPath(state.cfg.pathPoints());

        Position fixed = resetPos(new Position(bornPos.getX(), bornPos.getY(), bornPos.getZ()), objGuid, true, true, 8);
        Position spawnPos = fixed != null ? fixed : bornPos;
        npc.setPosition(spawnPos);
        npc.setDirection(bornDir);

        registerUnit(npc);
        npc.applyOccupyPathMoveIfNeeded();
        return npc;
    }

    public void notifyBornSoler(long objGuid, int objType, int campId, Position bornPos) {
        if (objGuid <= 0 || objType <= 0 || bornPos == null) {
            return;
        }
        GSToGC.BornSoler msg = GSToGC.BornSoler.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBornSolder)
                .setType(objType)
                .setCamp(campId)
                .setPos(GSToGC.Pos.newBuilder()
                        .setX((int) Math.round(bornPos.getX()))
                        .setZ((int) Math.round(bornPos.getZ()))
                        .build())
                .setGuid(objGuid)
                .build();

        if (sightSystem != null) {
            sightSystem.aoiSendToVisibleWatchers(objGuid,
                    GSToGC.MsgID.eMsgToGCFromGS_NotifyBornSolder_VALUE,
                    msg);
        } else if (battleOutbound != null) {
            battleOutbound.broadcast(battleId, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifyBornSolder_VALUE);
        }
    }

    private void onAltarBornSoldierDead(NPC npc) {
        if (npc == null) {
            return;
        }
        int altarId = npc.getBelongAltar();
        if (altarId <= 0) {
            return;
        }
        AltarBornSoldierState state = altarBornSoldierStates.get(altarId);
        if (state != null && state.aliveBornNum > 0) {
            state.aliveBornNum -= 1;
        }
    }

    private void removeAltarBornSoldierState(int altarId) {
        if (altarId <= 0) {
            return;
        }
        altarBornSoldierStates.remove(altarId);
    }

    /**
     * 启用指定 step 的 Guide 出兵配置（对齐 C++ `eDotype_BornSolder -> AddGuideNpc`）。
     */

    public void enableGuideBornSoldierByStep(int mapId, int stepId) {

        if (mapId <= 0 || stepId <= 0) {
            return;
        }
        if (shouldEnqueueToBattleThread()) {
            submitCommand(s -> s.enableGuideBornSoldierByStep(mapId, stepId));
            return;
        }
        GuideBornNpcConfigManager.GuideBornNpcCfg cfg = GuideBornNpcConfigManager.getInstance().getConfig(mapId, stepId);
        if (cfg == null || cfg.npcTypeIds() == null || cfg.npcTypeIds().isEmpty()) {
            return;
        }
        guideBornSoldierStates.computeIfAbsent(stepId, sid -> new GuideBornSoldierState(cfg, System.currentTimeMillis()));

    }

    /**
     * 按 closeTaskId 关闭 Guide 出兵（对齐 C++ `CheckStopBornSolder`）。
     */
    public void disableGuideBornSoldierByCloseStep(int closeStepId) {
        if (closeStepId <= 0) {
            return;
        }
        if (shouldEnqueueToBattleThread()) {
            submitCommand(s -> s.disableGuideBornSoldierByCloseStep(closeStepId));
            return;
        }
        guideBornSoldierStates.entrySet().removeIf(e -> e.getValue() != null && e.getValue().cfg != null && e.getValue().cfg.closeTaskId() == closeStepId);
    }

    private void processGuideBornSoldier(long nowMillis) {
        if (guideBornSoldierStates.isEmpty()) {
            return;
        }
        for (GuideBornSoldierState state : guideBornSoldierStates.values()) {
            if (state == null || state.cfg == null) {
                continue;
            }
            boolean isGuideWildMonster = state.cfg.campId() == -1;
            if (!isGuideWildMonster && state.nextBornTimeMillis > nowMillis) {
                continue;
            }

            List<Integer> ids = state.cfg.npcTypeIds();

            if (ids == null || ids.isEmpty()) {
                continue;
            }
            if (state.cursor < 0 || state.cursor >= ids.size()) {
                state.cursor = 0;
            }

            int npcTypeId = Math.max(0, ids.get(state.cursor));
            if (npcTypeId > 0 && (!isGuideWildMonster || canWildMonsterSpawn(npcTypeId, nowMillis))) {
                spawnGuideNpc(state, npcTypeId);
            }

            state.cursor += 1;
            if (state.cursor >= ids.size()) {
                state.cursor = 0;
                state.nextBornTimeMillis = nowMillis + Math.max(0, state.cfg.bornAheadTimeMs());
            } else {
                state.nextBornTimeMillis = nowMillis + Math.max(0, state.cfg.bornSpaceTimeMs());
            }
        }
    }

    private void spawnGuideNpc(GuideBornSoldierState state, int npcTypeId) {
        Position bornPos = state.cfg.bornPos() != null ? state.cfg.bornPos() : new Position(0, 0, 0);
        Vector3 bornDir = state.cfg.bornDir() != null ? state.cfg.bornDir() : new Vector3(1, 0, -0.1);

        boolean isWildMonster = state.cfg.campId() == -1;
        if (isWildMonster) {
            spawnWildMonsterNpc("guide-born-" + npcTypeId, bornPos, bornDir, npcTypeId, npcTypeId, Math.max(0, state.cfg.bornSpaceTimeMs()));
            return;
        }

        long objGuid = nextSummonObjGuid();
        if (objGuid <= 0) {
            return;
        }

        NPC npc = new NPC(
                objGuid,
                npcTypeId,
                "guide-born-" + npcTypeId,
                toGuideCamp(state.cfg.campId()),
                1000,
                0,
                30,
                10,
                4
        ) {
            @Override
            protected void processAI(long currentTime, long deltaTime) {
            }
        };
        npc.setOccupyPath(state.cfg.pathPoints());

        Position fixed = resetPos(new Position(bornPos.getX(), bornPos.getY(), bornPos.getZ()), objGuid, true, true, 8);
        Position spawnPos = fixed != null ? fixed : bornPos;
        npc.setPosition(spawnPos);
        npc.setDirection(bornDir);

        registerUnit(npc);

        // 对齐 C++ Soldier AI `SetOccupyPath`：出生即按配置路径推进。
        npc.applyOccupyPathMoveIfNeeded();
    }

    private void spawnWildMonsterNpc(String npcName, Position bornPos, Vector3 bornDir,
                                     int npcTypeId, int belongPoint, long nextBornTimeCfgMillis) {
        long objGuid = nextSummonObjGuid();
        if (objGuid <= 0 || npcTypeId <= 0 || belongPoint <= 0) {
            return;
        }
        Position spawnBornPos = bornPos != null ? bornPos : new Position(0, 0, 0);
        Vector3 spawnBornDir = bornDir != null ? bornDir : new Vector3(1, 0, -0.1);

        NPC npc = new NPC(
                objGuid,
                npcTypeId,
                npcName,
                GameObjectCamp.MONSTER,
                1000,
                0,
                30,
                10,
                4
        ) {
            @Override
            protected void processAI(long currentTime, long deltaTime) {
            }
        };
        npc.setObjectType(GameObjectType.MONSTER);

        Position fixed = resetPos(new Position(spawnBornPos.getX(), spawnBornPos.getY(), spawnBornPos.getZ()), objGuid, true, true, 8);
        Position spawnPos = fixed != null ? fixed : spawnBornPos;
        npc.setPosition(spawnPos);
        npc.setDirection(spawnBornDir);

        // 对齐 C++ `SetWMBornPos/SetBelongPoint`。
        npc.setWmBornPos(spawnPos);
        npc.setBelongPoint(belongPoint);
        // 对齐 C++ `AddCurtWildMonsterBornInfo`：记录点位存活怪与刷新配置。
        registerWildMonsterBornInfo(belongPoint, npcTypeId, nextBornTimeCfgMillis);

        registerUnit(npc);

        // 对齐 C++ Wild AI：以出生点作为返回中心（最小闭环）。
        var ai = npc.getAiController();
        if (ai != null) {
            Position wmBornPos = npc.getWmBornPos();
            ai.setPatrolCenter((float) wmBornPos.getX(), (float) wmBornPos.getZ(), 50f);
        }
    }

    private boolean canWildMonsterSpawn(int pointId, long nowMillis) {
        if (pointId <= 0) {
            return true;
        }
        WildMonsterBornInfo info = wildMonsterBornInfos.get(pointId);
        if (info == null) {
            return true;
        }
        if (!info.aliveMonsterTypeIds.isEmpty()) {
            return false;
        }
        long nextBornTime = info.nextBornTimeMillis;
        return nextBornTime <= 0 || nowMillis >= nextBornTime;
    }

    private void registerWildMonsterBornInfo(int pointId, int monsterTypeId, long nextBornTimeCfgMillis) {
        if (pointId <= 0 || monsterTypeId <= 0) {
            return;
        }
        if (shouldEnqueueToBattleThread()) {
            submitCommand(s -> s.registerWildMonsterBornInfo(pointId, monsterTypeId, nextBornTimeCfgMillis));
            return;
        }
        wildMonsterBornInfos.compute(pointId, (pid, old) -> {
            WildMonsterBornInfo info = old != null ? old : new WildMonsterBornInfo();
            info.nextBornTimeCfgMillis = Math.max(0, nextBornTimeCfgMillis);
            info.nextBornTimeMillis = 0;
            info.aliveMonsterTypeIds.add(monsterTypeId);
            return info;
        });
    }

    private void onWildMonsterDead(NPC npc) {
        if (npc == null) {
            return;
        }
        int pointId = npc.getBelongPoint();
        if (pointId <= 0) {
            return;
        }
        if (shouldEnqueueToBattleThread()) {
            submitCommand(s -> s.onWildMonsterDead(npc));
            return;
        }
        WildMonsterBornInfo info = wildMonsterBornInfos.get(pointId);
        if (info == null) {
            return;
        }
        info.aliveMonsterTypeIds.remove(Math.max(0, npc.getNpcTypeId()));
        if (info.aliveMonsterTypeIds.isEmpty()) {
            info.nextBornTimeMillis = System.currentTimeMillis() + Math.max(0, info.nextBornTimeCfgMillis);
        }
    }

    int getGuideWildMonsterAliveCount(int pointId) {
        WildMonsterBornInfo info = wildMonsterBornInfos.get(pointId);
        return info == null ? 0 : info.aliveMonsterTypeIds.size();
    }

    long getGuideWildMonsterNextBornTimeMillis(int pointId) {
        WildMonsterBornInfo info = wildMonsterBornInfos.get(pointId);
        return info == null ? 0 : info.nextBornTimeMillis;
    }

    int getAltarBornAliveCount(int altarId) {
        AltarBornSoldierState state = altarBornSoldierStates.get(altarId);
        return state == null ? 0 : Math.max(0, state.aliveBornNum);
    }

    long getAltarBornNextBornTimeMillis(int altarId) {
        AltarBornSoldierState state = altarBornSoldierStates.get(altarId);
        return state == null ? 0 : state.nextBornTimeMillis;
    }

    boolean hasAltarBornSoldierState(int altarId) {
        return altarId > 0 && altarBornSoldierStates.containsKey(altarId);
    }

    private static GameObjectCamp toGuideCamp(int campId) {

        if (campId == -1) {
            return GameObjectCamp.MONSTER;
        }
        return GameObjectCamp.fromCode(campId);
    }


    /**
     * 检查对象是否允许被攻击/扣血。


     * <p>
     * 默认为 true；当存在 checker 时以 checker 为准。
     */
    public boolean checkObjCanBeHurt(GameUnit beHurtObj, GameUnit atkObj) {
        BiPredicate<GameUnit, GameUnit> checker = this.objCanBeHurtChecker;
        if (checker == null) {
            return true;
        }
        try {
            return checker.test(beHurtObj, atkObj);
        } catch (Exception e) {
            logger.warn("checkObjCanBeHurt checker threw exception, fallback to allow. battleId={}", battleId, e);
            return true;
        }
    }


    /**
     * 设置 battle 随机种子（测试/调试用）。
     * <p>
     * 注意：应在 battle start 之前调用以避免“半程换 seed”导致随机序列突变。
     */
    public void setRandomSeed(long seed) {


        this.randomSeed = seed;
        this.rng.setSeed(seed);
    }



    /**
     * 生成召唤物 objguid。
     * 低 32 位最高位标记为 1，尽量避免与英雄 (idx+1) 的低位冲突。
     */
    public long nextSummonObjGuid() {
        long seq = summonObjGuidSeq.incrementAndGet();
        long low = 0x80000000L | (seq & 0x7fffffffL);
        return (battleId << 32) | (low & 0xffffffffL);
    }

    /**
     * 生成战斗内唯一的效果实例 ID。
     */
    public long nextUniqueEffectId() {
        long seq = uniqueEffectIdSeq.incrementAndGet();
        return (battleId << 32) | (seq & 0xffffffffL);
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

    public SightSystem getSightSystem() {
        return sightSystem;
    }

    public UnitRegistry getUnitRegistry() {
        return unitRegistry;
    }

    public PlayerRegistry getPlayerRegistry() {
        return playerRegistry;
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
        if (effect == null) {
            return;
        }
        if (shouldEnqueueToBattleThread()) {
            submitCommand(s -> s.addEffect(effect, nowMillis, triggerDelayOverrideMs));
            return;
        }
        effectManager.addEffect(effect, nowMillis, triggerDelayOverrideMs);
    }


    /**
     * 对齐 C++ `CSSEffectMgr::AddEffectsFromCfg`：通过 effectId 列表展开并创建效果实例。
     * <p>
     * 说明：当前 Java 版做“最小闭环”的链式展开能力：
     * - effectId -> EffectConfig 查表（由 {@link SkillConfigManager} 维护索引）
     * - 逐个创建 {@link SkillEffect} 并交给 {@link BattleEffectManager} 统一调度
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
        // 兼容测试/扩展：若子类仅覆写了 4 参版本，则优先让其接管（避免触发不到录制逻辑）。
        if (isAddEffectsFromCfg4ArgsOverridden()) {
            addEffectsFromCfg(effectIds, caster, targets, nowMillis);
            return;
        }
        addEffectsFromCfg(effectIds, caster, targets, nowMillis, startSkillUnit, sourceSkill, null, null, 8);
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
        // 兼容测试/扩展：若子类仅覆写了 4 参版本，则优先让其接管（避免触发不到录制逻辑）。
        if (isAddEffectsFromCfg4ArgsOverridden()) {
            addEffectsFromCfg(effectIds, caster, targets, nowMillis);
            return;
        }
        addEffectsFromCfg(effectIds, caster, targets, nowMillis, startSkillUnit, sourceSkill, chainPos, chainDir, 8);
    }


    /**
     * 对齐 C++ `CSSEffectMgr::AddEffectsFromCfg`：结构化 nextCfg（支持 delay/dependedArr）。
     */
    public void addEffectsFromNextCfgs(List<EffectConfig.NextEffectCfg> nextCfgs,
                                       GameUnit caster,
                                       List<GameUnit> targets,
                                       long nowMillis,
                                       GameUnit startSkillUnit) {
        addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis, startSkillUnit, null);
    }

    /**
     * 扩展入口：结构化 nextCfg + 源技能上下文透传。
     */
    public void addEffectsFromNextCfgs(List<EffectConfig.NextEffectCfg> nextCfgs,
                                       GameUnit caster,
                                       List<GameUnit> targets,
                                       long nowMillis,
                                       GameUnit startSkillUnit,
                                       Skill sourceSkill) {
        addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis, startSkillUnit, sourceSkill, null, null, 8);
    }

    /**
     * 扩展入口：结构化 nextCfg + 源技能上下文 + pos/dir 快照透传。
     */
    public void addEffectsFromNextCfgs(List<EffectConfig.NextEffectCfg> nextCfgs,
                                       GameUnit caster,
                                       List<GameUnit> targets,
                                       long nowMillis,
                                       GameUnit startSkillUnit,
                                       Skill sourceSkill,
                                       Position chainPos,
                                       Vector3 chainDir) {
        addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis, startSkillUnit, sourceSkill, chainPos, chainDir, 8);
    }

    public void addEffectsFromNextCfgs(List<EffectConfig.NextEffectCfg> nextCfgs,
                                       GameUnit caster,
                                       List<GameUnit> targets,
                                       long nowMillis) {
        addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis, null);
    }





    /**
     * 兼容：判断子类是否覆写了 4 参 addEffectsFromCfg（主要用于单测的 RecordingSession）。
     */
    private transient Boolean overrideAddEffectsFromCfg4Args;

    private boolean isAddEffectsFromCfg4ArgsOverridden() {
        Boolean v = overrideAddEffectsFromCfg4Args;
        if (v != null) {
            return v;
        }
        boolean overridden = false;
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


    private void addEffectsFromCfg(List<Integer> effectIds,

                                   GameUnit caster,

                                   List<GameUnit> targets,
                                   long nowMillis,
                                   GameUnit startSkillUnit,
                                   Skill sourceSkill,
                                   Position chainPos,
                                   Vector3 chainDir,
                                   int depth) {

        if (effectIds == null || effectIds.isEmpty()) {
            return;
        }
        if (depth <= 0) {
            return;
        }
        if (shouldEnqueueToBattleThread()) {
            int nextDepth = depth - 1;
            submitCommand(s -> s.addEffectsFromCfg(effectIds, caster, targets, nowMillis, startSkillUnit, sourceSkill, chainPos, chainDir, nextDepth));
            return;
        }



        SkillConfigManager cfgMgr = SkillConfigManager.getInstance();

        // 对齐 C++：召唤物/士兵等把 master 重映射到父英雄（避免被动/归属错误）。
        GameUnit master = resolveMasterAsHero(caster);
        if (master == null) {
            master = caster;
        }

        // 兼容字段：当链路层没有 NextEffectCfg 时，允许直接用 EffectConfig 级别的 dependedArr 兜底。
        // 对齐 C++ AddEffectsFromCfg：依赖挂接按顺序生效（只认“最近一个被依赖者”）。
        SkillEffect dependedOwner = null;
        java.util.List<Integer> dependedArr = null;

        for (Integer idObj : effectIds) {
            int effectId = (idObj != null) ? idObj : 0;
            if (effectId <= 0) {
                continue;
            }

            EffectConfig cfg = cfgMgr.getEffectConfig(effectId);
            if (cfg == null) {
                continue;
            }

            SkillEffect effect = SkillEffectFactory.createEffect(cfg, master, targets != null ? targets : java.util.Collections.emptyList(), nowMillis);
            if (effect == null) {
                continue;
            }

            effect.setStartSkillUnit(startSkillUnit);
            effect.setSourceSkill(sourceSkill);

            // 对齐 C++ AddEffectsFromCfg：固化本次链路的 pos/dir（delay 触发时也必须使用该快照）。
            Position pos = chainPos;
            if (pos == null && startSkillUnit != null) {
                pos = startSkillUnit.getPosition();
            }
            if (pos == null && master != null) {
                pos = master.getPosition();
            }
            if (pos != null) {
                effect.setChainPos(pos);
            }

            Vector3 dir = chainDir;
            if (dir == null && master != null) {
                dir = master.getDirection();
            }
            if (dir != null) {
                // 统一归一化到 XZ 平面，避免数值噪声影响范围/扇形等判定。
                Vector3 nd = BattleMath.normalizeXZ(dir);
                effect.setChainDir(nd != null ? nd : dir);
            }

            // 若当前存在“被依赖者”，且本效果命中其 dependedArr，则挂接为依赖者。
            if (dependedOwner != null && dependedArr != null && !dependedArr.isEmpty() && dependedArr.contains(effectId)) {
                dependedOwner.addDependentEffect(effect);
            }

            // 若当前 cfg 声明了 dependedArr，则它成为新的“被依赖者”（覆盖此前的 owner）。
            java.util.List<Integer> selfDependedArr = cfg.getDependentEffectIds();
            if (selfDependedArr != null && !selfDependedArr.isEmpty()) {
                dependedOwner = effect;
                dependedArr = selfDependedArr;
            }

            // uniqueId 分配由 BattleEffectManager 统一完成。
            addEffect(effect, nowMillis);
        }




    }







    private void addEffectsFromNextCfgs(List<EffectConfig.NextEffectCfg> nextCfgs,
                                        GameUnit caster,
                                        List<GameUnit> targets,
                                        long nowMillis,
                                        GameUnit startSkillUnit,
                                        Skill sourceSkill,
                                        Position chainPos,
                                        Vector3 chainDir,
                                        int depth) {


        if (nextCfgs == null || nextCfgs.isEmpty()) {
            return;
        }
        if (depth <= 0) {
            return;
        }
        if (shouldEnqueueToBattleThread()) {
            int nextDepth = depth - 1;
            submitCommand(s -> s.addEffectsFromNextCfgs(nextCfgs, caster, targets, nowMillis, startSkillUnit, sourceSkill, chainPos, chainDir, nextDepth));

            return;
        }

        SkillConfigManager cfgMgr = SkillConfigManager.getInstance();

        GameUnit master = resolveMasterAsHero(caster);
        if (master == null) {
            master = caster;
        }

        // 对齐 C++ AddEffectsFromCfg(nextCfg)：依赖挂接按顺序生效（只认“最近一个被依赖者”）。
        SkillEffect dependedOwner = null;
        EffectConfig.NextEffectCfg dependedOwnerCfg = null;

        for (EffectConfig.NextEffectCfg n : nextCfgs) {
            if (n == null) {
                continue;
            }
            int effectId = n.getEffectId();
            if (effectId <= 0) {
                continue;
            }

            EffectConfig cfg = cfgMgr.getEffectConfig(effectId);
            if (cfg == null) {
                continue;
            }

            SkillEffect effect = SkillEffectFactory.createEffect(cfg, master, targets != null ? targets : java.util.Collections.emptyList(), nowMillis);
            if (effect == null) {
                continue;
            }

            effect.setStartSkillUnit(startSkillUnit);
            effect.setSourceSkill(sourceSkill);

            // 对齐 C++ AddEffectsFromCfg：固化本次链路的 pos/dir（delay 触发时也必须使用该快照）。
            Position pos = chainPos;
            if (pos == null && startSkillUnit != null) {
                pos = startSkillUnit.getPosition();
            }
            if (pos == null && master != null) {
                pos = master.getPosition();
            }
            if (pos != null) {
                effect.setChainPos(pos);
            }

            Vector3 dir = chainDir;
            if (dir == null && master != null) {
                dir = master.getDirection();
            }
            if (dir != null) {
                Vector3 nd = BattleMath.normalizeXZ(dir);
                effect.setChainDir(nd != null ? nd : dir);
            }

            // 若当前存在“被依赖者”，且本效果命中其 dependedArr，则挂接为依赖者。
            if (dependedOwner != null && dependedOwnerCfg != null && dependedOwnerCfg.hasDepended(effectId)) {
                dependedOwner.addDependentEffect(effect);
            }

            // 若当前条目声明了 dependedArr，则它成为新的“被依赖者”（覆盖此前的 owner）。
            java.util.List<Integer> selfDependedArr = n.getDependedArr();
            if (selfDependedArr != null && !selfDependedArr.isEmpty()) {
                dependedOwner = effect;
                dependedOwnerCfg = n;
            }

            // uniqueId 分配由 BattleEffectManager 统一完成。
            addEffect(effect, nowMillis, n.getDelayMs());
        }

    }

    /**
     * 对齐 C++ `GetFatherHeroGUID`：把召唤物/士兵的 master 重映射到父英雄。
     * <p>
     * 说明：该方法仅做对象链路解析，不修改战斗状态。
     */
    public GameUnit resolveMasterAsHeroForEffects(GameUnit master) {
        return resolveMasterAsHero(master);
    }

    private GameUnit resolveMasterAsHero(GameUnit master) {
        if (master == null) {
            return null;
        }
        if (master.isHero()) {
            return master;
        }

        GameUnit cur = master;
        for (int i = 0; i < 8; i++) {
            long father = cur.getMasterGuid();
            if (father <= 0 || father == cur.getObjectId()) {
                break;
            }
            GameUnit next = getUnit(father);
            if (next == null) {
                break;
            }
            if (next.isHero()) {
                return next;
            }
            cur = next;
        }
        return master;
    }


    public GameUnit getUnit(long objGuid) {
        return unitRegistry.getUnit(objGuid);
    }



    public java.util.Collection<GameUnit> getAllUnits() {
        return unitRegistry.getAllUnits();
    }

    public SkillManager getSkillManager(long objGuid) {
        return unitRegistry.getSkillManager(objGuid);
    }

    public StatusEffectManager getStatusEffectManager(long objGuid) {
        return unitRegistry.getStatusEffectManager(objGuid);
    }


    public Long resolvePlayerGuidByHeroObjGuid(long heroObjGuid) {
        return playerRegistry.resolvePlayerGuidByHeroObjGuid(heroObjGuid);
    }


    public void setLockedTarget(long playerGuid, long targetObjGuid) {
        if (playerGuid <= 0) {
            return;
        }
        if (shouldEnqueueToBattleThread()) {
            submitCommand(s -> s.setLockedTarget(playerGuid, targetObjGuid));
            return;
        }


        playerRegistry.setLockedTarget(playerGuid, targetObjGuid);
    }

    public void setPlayerObserver(long playerGuid, boolean isObserver) {
        if (playerGuid <= 0) {
            return;
        }
        if (shouldEnqueueToBattleThread()) {
            submitCommand(s -> s.setPlayerObserver(playerGuid, isObserver));
            return;
        }
        playerRegistry.setObserver(playerGuid, isObserver);
    }

    public boolean isPlayerObserver(long playerGuid) {
        return playerGuid > 0 && playerRegistry.isObserver(playerGuid);
    }


    public Long getLockedTarget(long playerGuid) {
        return playerRegistry.getLockedTarget(playerGuid);
    }

    
    public int getMaxPlayers() {
        return maxPlayers;
    }
    
    public List<BattlePlayer> getPlayers() {
        return new ArrayList<>(players.values());
    }
    
    public int getQueueSize() {
        return inbox.getMessageQueueSize() + inbox.getCommandQueueSize();
    }
    
    public boolean isRunning() {
        return running.get();
    }
    
    public Thread getProcessingThread() {
        return processingThread;
    }
}

  