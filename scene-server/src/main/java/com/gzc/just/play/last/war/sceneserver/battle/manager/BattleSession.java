package com.gzc.just.play.last.war.sceneserver.battle.manager;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.effect.StatusEffectManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitListener;
import com.gzc.just.play.last.war.sceneserver.skill.SkillManager;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.CssSightMgr;
import com.gzc.just.play.last.war.sceneserver.ai.BehaviorTree;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotHeroBehaviorTreeFactory;
import com.google.protobuf.Message;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.List;
import java.util.ArrayList;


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
    private volatile Thread processingThread;
    private final AtomicBoolean running;
    private final AtomicBoolean started;

    /** battle 使用的导航网格（按 mapId 绑定）。 */
    private volatile GridNavMap navMap;
    
    // 消息队列，线程安全
    private final ConcurrentLinkedQueue<BattleMessageContext> messageQueue = new ConcurrentLinkedQueue<>();
    
    // 战斗参与者列表
    private final ConcurrentHashMap<Long, BattlePlayer> players = new ConcurrentHashMap<>();

    /** 玩家 guid -> 英雄 objguid 映射（用于把输入消息路由到战斗实体）。 */
    private final ConcurrentHashMap<Long, Long> playerToHeroObjGuid = new ConcurrentHashMap<>();

    /** 英雄 objguid -> 运行时状态（位置/朝向等）。 */
    private final ConcurrentHashMap<Long, HeroRuntime> heroRuntimes = new ConcurrentHashMap<>();

    /** objguid -> 战斗单位（英雄/NPC/建筑等）。 */
    private final ConcurrentHashMap<Long, GameUnit> units = new ConcurrentHashMap<>();

    /** objguid -> BattleSession，用于从单位反查战斗（召唤/驱散等效果需要）。 */
    private static final ConcurrentHashMap<Long, BattleSession> unitToSession = new ConcurrentHashMap<>();

    /** 召唤物 objguid 生成器（低 32 位使用高位标记避免与英雄 idx 冲突）。 */
    private final AtomicLong summonObjGuidSeq = new AtomicLong(0);

    /** 对齐 C++ battle->GetUniqueEffectID()：战斗内效果实例 ID 生成器。 */
    private final AtomicLong uniqueEffectIdSeq = new AtomicLong(0);

    /** objguid -> 技能管理器（按战斗会话隔离）。 */
    private final ConcurrentHashMap<Long, SkillManager> unitSkillManagers = new ConcurrentHashMap<>();

    /** objguid -> 状态效果管理器（按战斗会话隔离）。 */
    private final ConcurrentHashMap<Long, StatusEffectManager> unitStatusEffectManagers = new ConcurrentHashMap<>();

    /** 英雄 objguid -> 玩家 guid（便于从单位反查玩家）。 */
    private final ConcurrentHashMap<Long, Long> heroObjGuidToPlayerGuid = new ConcurrentHashMap<>();

    /** 玩家 guid -> 锁定目标 objguid（对应 GCToSS.LockTar）。 */
    private final ConcurrentHashMap<Long, Long> playerLockedTargetObjGuid = new ConcurrentHashMap<>();

    /** 标记玩家是否为 AI 机器人（由 BattleService/CreateBattle 下发）。 */
    private final ConcurrentHashMap<Long, Boolean> playerIsAiRobot = new ConcurrentHashMap<>();

    /** AI 玩家 -> 行为树（在 battle 线程内 tick，输出 GCToSS 输入消息）。 */
    private final ConcurrentHashMap<Long, BehaviorTree> playerRobotBehaviorTrees = new ConcurrentHashMap<>();

    /** AI 玩家 -> 上次 tick 时间（避免每 50ms 过度刷输入）。 */
    private final ConcurrentHashMap<Long, Long> playerRobotLastTickMillis = new ConcurrentHashMap<>();
    
    // 战斗状态
    private volatile BattleState battleState = BattleState.PREPARING;

    // 消息处理器
    private volatile BattleMessageProcessor battleMessageProcessor;

    // 出站广播（GS->GC），用于 tick 内同步
    private volatile BattleOutbound battleOutbound;

    // 单播回包（GS->GC），用于视野增量等定向同步
    private volatile BattleUnicastOutbound battleUnicastOutbound;

    private static final long SIGHT_SYNC_INTERVAL_MS = 200;
    /** 对齐 C++：500ms 一次全量更新；非全量 tick 仅更新敏感对象（降低 O(players*units) 的压力）。 */
    private static final long SIGHT_FULL_UPDATE_INTERVAL_MS = 500;
    private static final double DEFAULT_SIGHT_RANGE = 35.0;
    private volatile long lastSightSyncMillis = 0;
    private volatile long lastSightFullUpdateMillis = 0;

    /** playerGuid -> 当前已“出现在客户端”的 objguid 集合（用于增量 diff）。 */
    private final ConcurrentHashMap<Long, java.util.Set<Long>> playerVisibleObjGuids = new ConcurrentHashMap<>();

    /** 对齐 C++ CSSightMgr 的视野系统（多Sight/child/敏感对象更新骨架）。 */
    private final CssSightMgr cssSightMgr = new CssSightMgr();


    private static final long MOVE_SYNC_INTERVAL_MS = 100;
    private final ConcurrentHashMap<Long, UnitMoveSyncState> unitMoveSyncStates = new ConcurrentHashMap<>();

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
     * Hero 运行时数据（最小版本：只维护位置与朝向，后续阶段再加血量/技能/BUFF等）。
     */
    public static class HeroRuntime {
        private final long guid;
        private final int camp;
        private final int heroTypeId;
        private volatile int x;
        private volatile int z;
        private volatile int angle;

        public HeroRuntime(long guid, int camp, int heroTypeId, int x, int z, int angle) {
            this.guid = guid;
            this.camp = camp;
            this.heroTypeId = heroTypeId;
            this.x = x;
            this.z = z;
            this.angle = angle;
        }

        public long getGuid() {
            return guid;
        }

        public int getCamp() {
            return camp;
        }

        public int getHeroTypeId() {
            return heroTypeId;
        }

        public int getX() {
            return x;
        }

        public int getZ() {
            return z;
        }

        public int getAngle() {
            return angle;
        }

        public void setPos(int x, int z, int angle) {
            this.x = x;
            this.z = z;
            this.angle = angle;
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
     * 停止战斗会话
     */
    public void stop() {
        running.set(false);
        battleState = BattleState.FINISHED;

        // 清理 unit->session 映射，避免长时间占用。
        for (Long objGuid : units.keySet()) {
            if (objGuid != null) {
                unitToSession.remove(objGuid);
            }
        }
        
        // 等待处理线程结束
        if (processingThread != null && processingThread.isAlive()) {
            try {
                processingThread.join(2000); // 最多等待2秒
            } catch (InterruptedException e) {
                logger.warn("Interrupted while waiting for battle thread to stop: {}", battleId, e);
                Thread.currentThread().interrupt();
            }
        }
        
        logger.info("Stopped battle session: {} ({})", battleId, battleName);
    }
    
    /**
     * 添加玩家到战斗
     * @param playerId 玩家ID
     * @param playerName 玩家名称
     * @return 是否成功添加
     */
    public boolean addPlayer(long playerId, String playerName) {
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
        BattlePlayer player = players.remove(playerId);

        playerToHeroObjGuid.remove(playerId);
        playerLockedTargetObjGuid.remove(playerId);
        playerVisibleObjGuids.remove(playerId);
        playerIsAiRobot.remove(playerId);
        playerRobotBehaviorTrees.remove(playerId);
        playerRobotLastTickMillis.remove(playerId);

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
        
        if (!players.containsKey(playerId)) {
            logger.warn("Player {} is not in battle {}, ignoring message: {}", 
                       playerId, battleId, messageId);
            return false;
        }
        
        // 将消息加入队列
        BattleMessageContext messageContext = new BattleMessageContext(playerId, messageId, messageBytes, ctx);
        messageQueue.offer(messageContext);
        
        logger.debug("Submitted message {} from player {} to battle {} queue size: {}", 
                    messageId, playerId, battleId, messageQueue.size());
        
        return true;
    }

    
    /**
     * 开始战斗
     */
    public void startBattle() {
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
                    // 1) 每 tick 先处理输入消息（限制上限，避免被消息饿死 tick）
                    int drained = 0;
                    while (drained < MAX_MESSAGES_PER_TICK) {
                        BattleMessageContext messageContext = messageQueue.poll();
                        if (messageContext == null) {
                            break;
                        }
                        processBattleMessage(messageContext);
                        drained++;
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
            // 处理剩余消息
            while (!messageQueue.isEmpty()) {
                BattleMessageContext messageContext = messageQueue.poll();
                if (messageContext != null) {
                    try {
                        processBattleMessage(messageContext);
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
     * @param messageContext 消息上下文
     */
    private void processBattleMessage(BattleMessageContext messageContext) {
        long playerId = messageContext.getPlayerId();
        int messageId = messageContext.getMessageId();
        byte[] messageBytes = messageContext.getMessageBytes();
        ChannelHandlerContext ctx = messageContext.getCtx();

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
        for (GameUnit unit : units.values()) {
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

                StatusEffectManager effects = unitStatusEffectManagers.get(unit.getObjectId());
                if (effects != null) {
                    effects.updateEffects(nowMillis, deltaMillis);
                }


                // 2) 技能心跳（驱动技能状态机/技能效果）
                SkillManager sm = unitSkillManagers.get(unit.getObjectId());
                if (sm != null) {
                    sm.heartBeat(nowMillis, (int) deltaMillis);
                }

                // 3) 移动同步（RunningState/FreeState）
                syncUnitMovementIfNeeded(unit, nowMillis);

                // 4) 生命周期：召唤物死亡后自动移除（客户端走 Disappear，彻底闭环）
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

        // 4) 视野增量（Appear/Disappear）同步
        try {
            updateSightIfNeeded(nowMillis);
        } catch (Exception e) {
            logger.debug("[BATTLE_SIGHT] update failed: battleId={}", battleId, e);
        }

        // 5) 机器人 AI：驱动 AI 玩家输入（行为树 -> GCToSS 消息），复用同一套输入执行链路
        try {
            tickRobotAiIfNeeded(nowMillis);
        } catch (Exception e) {
            logger.debug("[BATTLE_AI] tick failed: battleId={} now={}", battleId, nowMillis, e);
        }

        // 6) DEBUG 观测
        if (logger.isDebugEnabled() && (nowMillis - lastDebugLogMillis) >= 5000) {
            lastDebugLogMillis = nowMillis;
            logger.debug("[BATTLE_TICK] battleId={} ticks={} queueSize={} players={} units={}", battleId, tickCount, messageQueue.size(), players.size(), units.size());
        }
    }

    private void updateSightIfNeeded(long nowMillis) {
        if (battleUnicastOutbound == null) {
            return;
        }
        if (nowMillis - lastSightSyncMillis < SIGHT_SYNC_INTERVAL_MS) {
            return;
        }
        lastSightSyncMillis = nowMillis;

        if (playerToHeroObjGuid.isEmpty() || units.isEmpty()) {
            return;
        }

        // 统一在 tick 时做一次快照，避免并发 map 在遍历时抖动。
        final java.util.ArrayList<Long> watcherSnapshot = new java.util.ArrayList<>(playerToHeroObjGuid.keySet());
        final java.util.ArrayList<Long> objSnapshot = new java.util.ArrayList<>(units.keySet());

        CssSightMgr.WatcherSource watcherSource = new CssSightMgr.WatcherSource() {
            @Override
            public java.util.Collection<Long> getWatcherGuids() {
                return watcherSnapshot;
            }

            @Override
            public long getObserverObjGuid(long watcherGuid) {
                Long hero = playerToHeroObjGuid.get(watcherGuid);
                return hero != null ? hero : 0L;
            }

            @Override
            public double getSightRange(long watcherGuid) {
                long heroObjGuid = getObserverObjGuid(watcherGuid);
                GameUnit observer = units.get(heroObjGuid);
                return BattleSession.this.getSightRange(observer);
            }

            @Override
            public boolean isObWatcher(long watcherGuid) {
                // 当前阶段尚未引入 OB 玩家身份，先保留扩展点。
                return false;
            }

            @Override
            public java.util.Set<Long> getOrCreateVisibleSet(long watcherGuid, java.util.Collection<Long> seedAllObjects) {
                if (watcherGuid <= 0) {
                    return null;
                }
                return playerVisibleObjGuids.compute(watcherGuid, (k, v) -> {
                    if (v != null) {
                        return v;
                    }
                    if (seedAllObjects != null && !seedAllObjects.isEmpty()) {
                        return new java.util.HashSet<>(seedAllObjects);
                    }
                    return new java.util.HashSet<>();
                });
            }
        };

        CssSightMgr.ObjectSource objectSource = new CssSightMgr.ObjectSource() {
            @Override
            public java.util.Collection<Long> getObjectGuids() {
                return objSnapshot;
            }

            @Override
            public double getX(long objGuid) {
                GameUnit u = units.get(objGuid);
                return u != null ? u.getPosX() : 0.0;
            }

            @Override
            public double getZ(long objGuid) {
                GameUnit u = units.get(objGuid);
                return u != null ? u.getPosZ() : 0.0;
            }

            @Override
            public boolean isVisible(long objGuid) {
                GameUnit u = units.get(objGuid);
                return u != null && u.isVisible();
            }

            @Override
            public boolean isInvisible(long objGuid) {
                // 当前 Java 侧尚未实现“隐身”属性，先视为不隐身。
                return false;
            }

            @Override
            public boolean isSensitive(long objGuid) {
                GameUnit u = units.get(objGuid);
                if (u == null) {
                    return false;
                }
                // 对齐 C++：Hero 等“需要高频刷位置/状态”的对象先归为 Sensitive。
                return u.isHero() || u.isMoving();
            }
        };

        CssSightMgr.EventSink sink = new CssSightMgr.EventSink() {
            @Override
            public void onAppear(long watcherGuid, java.util.List<Long> objGuids) {
                sendAppear(watcherGuid, objGuids);
            }

            @Override
            public void onDisappear(long watcherGuid, java.util.List<Long> objGuids) {
                sendDisappear(watcherGuid, objGuids);
            }
        };

        // 对齐 C++：500ms 全量 diff，其余 tick 仅更新敏感对象。
        boolean fullUpdate = (nowMillis - lastSightFullUpdateMillis) >= SIGHT_FULL_UPDATE_INTERVAL_MS;
        if (fullUpdate) {
            lastSightFullUpdateMillis = nowMillis;
        }
        cssSightMgr.tick(nowMillis, fullUpdate, watcherSource, objectSource, sink);
    }

    private double getSightRange(GameUnit observer) {
        if (observer == null) {
            return DEFAULT_SIGHT_RANGE;
        }
        long r = observer.getVisibilityRange();
        if (r <= 0) {
            return DEFAULT_SIGHT_RANGE;
        }
        // 对齐当前测试地图尺度：默认把超大 range 收敛到一个可验证的范围
        return Math.min((double) r, 200.0);
    }

    private void sendDisappear(long playerGuid, java.util.List<Long> objGuids) {
        if (battleUnicastOutbound == null || objGuids == null || objGuids.isEmpty()) {
            return;
        }
        GSToGC.DisappearInfo.Builder b = GSToGC.DisappearInfo.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectDisappear);
        for (Long id : objGuids) {
            if (id != null && id > 0) {
                b.addGuid(id);
            }
        }
        GSToGC.DisappearInfo msg = b.build();
        battleUnicastOutbound.sendToUser(playerGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectDisappear_VALUE, msg.toByteArray());
    }

    private void sendAppear(long playerGuid, java.util.List<Long> objGuids) {
        if (battleUnicastOutbound == null || objGuids == null || objGuids.isEmpty()) {
            return;
        }
        GSToGC.GOAppear.Builder b = GSToGC.GOAppear.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear);

        for (Long id : objGuids) {
            if (id == null || id <= 0) {
                continue;
            }
            GameUnit u = units.get(id);
            if (u == null) {
                continue;
            }

            int x = (int) Math.round(u.getPosX());
            int z = (int) Math.round(u.getPosZ());
            int angle = calcAngleDeg(u.getDirection());

            GSToGC.ObjType objType = u.isHero() ? GSToGC.ObjType.ObjType_Hero : GSToGC.ObjType.ObjType_NPC;
            int objTypeId = 0;
            if (u instanceof com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero) {
                objTypeId = ((com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero) u).getHeroTypeId();
            } else if (u instanceof com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC) {
                objTypeId = ((com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC) u).getNpcTypeId();
            }

            b.addInfo(GSToGC.GOAppear.AppearInfo.newBuilder()
                    .setMasterguid(u.getMasterGuid())
                    .setObjguid(u.getObjectId())
                    .setCamp(u.getCamp() != null ? u.getCamp().getCode() : 0)
                    .setPos(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
                    .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                    .setHp(Math.max(0, u.getCurrentHealth()))
                    .setMp(Math.max(0, u.getCurrentMana()))
                    .setObjType(objType)
                    .setObjTypeId(objTypeId)
                    .build());
        }

        GSToGC.GOAppear msg = b.build();
        if (msg.getInfoCount() <= 0) {
            return;
        }
        battleUnicastOutbound.sendToUser(playerGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear_VALUE, msg.toByteArray());
    }


    /**
     * AOI 定向发送：把消息仅发送给“当前能看见该对象”的 watcher（对齐 C++ SendMsgToAllWatcher）。
     * <p>
     * 兜底：若尚未建立视野索引（或 unicast 不可用），则回退为全战斗广播。
     */
    private void aoiSendToVisibleWatchers(long objGuid, int otherMsgId, Message msg) {
        if (objGuid <= 0 || msg == null) {
            return;
        }

        if (battleUnicastOutbound == null) {
            if (battleOutbound != null) {
                battleOutbound.broadcast(battleId, msg, otherMsgId);
            }
            return;
        }

        java.util.Set<Long> watchers = cssSightMgr.getWatchersForObject(objGuid);
        java.util.HashSet<Long> dst = watchers.isEmpty() ? new java.util.HashSet<>() : new java.util.HashSet<>(watchers);

        // 确保对象自己的 owner 至少能收到（例如视野未初始化的首帧）。
        Long owner = heroObjGuidToPlayerGuid.get(objGuid);
        if (owner != null && owner > 0) {
            dst.add(owner);
        }

        if (dst.isEmpty()) {
            return;
        }

        byte[] payload = msg.toByteArray();
        for (Long playerGuid : dst) {
            if (playerGuid == null || playerGuid <= 0) {
                continue;
            }
            battleUnicastOutbound.sendToUser(playerGuid, otherMsgId, payload);
        }
    }

    private void syncUnitMovementIfNeeded(GameUnit unit, long nowMillis) {
        if (unit == null || (battleOutbound == null && battleUnicastOutbound == null)) {
            return;
        }

        long objGuid = unit.getObjectId();
        if (objGuid <= 0) {
            return;
        }

        // GS->GC 协议使用 int32 坐标
        int x = (int) Math.round(unit.getPosX());
        int z = (int) Math.round(unit.getPosZ());
        int angle = calcAngleDeg(unit.getDirection());
        boolean moving = unit.isMoving();

        UnitMoveSyncState st = unitMoveSyncStates.computeIfAbsent(objGuid, k -> new UnitMoveSyncState());

        boolean posChanged = (x != st.sentX) || (z != st.sentZ) || (angle != st.sentAngle);
        boolean shouldSend;

        if (moving) {
            shouldSend = (!st.sentInitialized) || (!st.sentMoving) || (posChanged && (nowMillis - st.lastSentAt) >= MOVE_SYNC_INTERVAL_MS);
            if (shouldSend) {
                int moveSpeed = (int) Math.max(0, Math.round(unit.getMoveSpeed()));
                GSToGC.RunningState msg = GSToGC.RunningState.newBuilder()
                        .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectRunState)
                        .setObjguid(objGuid)
                        .setPos(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
                        .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                        .setMovespeed(moveSpeed)
                        .build();
                aoiSendToVisibleWatchers(objGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectRunState_VALUE, msg);

                // 同步 HeroRuntime（如果是英雄）
                updateHeroPos(objGuid, x, z, angle);

                st.sentInitialized = true;
                st.sentMoving = true;
                st.sentX = x;
                st.sentZ = z;
                st.sentAngle = angle;
                st.lastSentAt = nowMillis;
            }
        } else {
            // 停止移动 or 静止时位置变化（例如 MoveTar/Teleport）都用 FreeState
            shouldSend = (!st.sentInitialized) || (st.sentMoving) || posChanged;
            if (shouldSend) {
                GSToGC.FreeState msg = GSToGC.FreeState.newBuilder()
                        .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState)
                        .setObjguid(objGuid)
                        .setPos(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
                        .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                        .build();
                aoiSendToVisibleWatchers(objGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState_VALUE, msg);

                // 同步 HeroRuntime（如果是英雄）
                updateHeroPos(objGuid, x, z, angle);

                st.sentInitialized = true;
                st.sentMoving = false;
                st.sentX = x;
                st.sentZ = z;
                st.sentAngle = angle;
                st.lastSentAt = nowMillis;
            }
        }
    }

    private static int calcAngleDeg(Vector3 dir) {
        if (dir == null) {
            return 0;
        }
        double dx = dir.getX();
        double dz = dir.getZ();
        if (Math.abs(dx) < 1e-6 && Math.abs(dz) < 1e-6) {
            return 0;
        }

        double deg = Math.toDegrees(Math.atan2(dz, dx));
        int angle = (int) Math.round(deg);
        angle %= 360;
        if (angle < 0) {
            angle += 360;
        }
        return angle;
    }

    private static final class UnitMoveSyncState {
        private boolean sentInitialized;
        private boolean sentMoving;
        private int sentX;
        private int sentZ;
        private int sentAngle;
        private long lastSentAt;
    }

    
    // ==================== AI 机器人（Hero 行为树） ====================

    public void setPlayerIsAi(long playerGuid, boolean isAi) {
        if (playerGuid <= 0) {
            return;
        }
        if (isAi) {
            playerIsAiRobot.put(playerGuid, Boolean.TRUE);
        } else {
            playerIsAiRobot.remove(playerGuid);
            playerRobotBehaviorTrees.remove(playerGuid);
            playerRobotLastTickMillis.remove(playerGuid);
        }
    }

    private void ensureRobotBehaviorTreeForHeroIfNeeded(GameUnit unit) {
        if (unit == null || !unit.isHero()) {
            return;
        }
        long heroObjGuid = unit.getObjectId();
        if (heroObjGuid <= 0) {
            return;
        }
        Long playerGuid = heroObjGuidToPlayerGuid.get(heroObjGuid);
        if (playerGuid == null || playerGuid <= 0) {
            return;
        }
        if (!Boolean.TRUE.equals(playerIsAiRobot.get(playerGuid))) {
            return;
        }
        playerRobotBehaviorTrees.computeIfAbsent(playerGuid, k -> RobotHeroBehaviorTreeFactory.createForHero(unit));
    }

    private void tickRobotAiIfNeeded(long nowMillis) {
        if (playerRobotBehaviorTrees.isEmpty()) {
            return;
        }
        for (var e : playerRobotBehaviorTrees.entrySet()) {
            long playerGuid = e.getKey();
            BehaviorTree tree = e.getValue();
            if (playerGuid <= 0 || tree == null) {
                continue;
            }

            long last = playerRobotLastTickMillis.getOrDefault(playerGuid, 0L);
            if (nowMillis - last < 150) {
                continue;
            }

            GameUnit owner = tree.getOwner();
            if (owner == null || owner.isDead() || owner.isDestroyed() || !owner.isActive()) {
                continue;
            }

            tree.tick(nowMillis);
            playerRobotLastTickMillis.put(playerGuid, nowMillis);
        }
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

    public GridNavMap getNavMap() {
        return navMap != null ? navMap : DEFAULT_NAV_MAP;
    }

    public void setNavMap(GridNavMap navMap) {
        this.navMap = navMap;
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

    
    public long getCreationTime() {
        return creationTime;
    }

    
    public long getCreateTime() {
        return creationTime;
    }
    
    public void bindPlayerHeroObjGuid(long playerId, long heroObjGuid) {
        if (playerId == 0 || heroObjGuid == 0) {
            return;
        }
        playerToHeroObjGuid.put(playerId, heroObjGuid);
        heroObjGuidToPlayerGuid.put(heroObjGuid, playerId);
    }

    public Long getPlayerHeroObjGuid(long playerId) {
        return playerToHeroObjGuid.get(playerId);
    }

    public void initHeroRuntime(long heroObjGuid, int camp, int heroTypeId, int x, int z, int angle) {
        if (heroObjGuid == 0) {
            return;
        }
        heroRuntimes.put(heroObjGuid, new HeroRuntime(heroObjGuid, camp, heroTypeId, x, z, angle));
    }

    public void updateHeroPos(long heroObjGuid, int x, int z, int angle) {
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

    public void registerUnit(GameUnit unit) {
        if (unit == null) {
            return;
        }
        long objGuid = unit.getObjectId();
        if (objGuid <= 0) {
            return;
        }

        // 召唤物需要“即时入场”：用添加前的快照来初始化 playerVisibleObjGuids，保证不会误判为已可见。
        boolean isSummon = isSummonUnit(unit);
        java.util.Set<Long> visibleSeedSnapshot = isSummon ? new java.util.HashSet<>(units.keySet()) : null;

        units.put(objGuid, unit);
        unitToSession.put(objGuid, this);
        unitSkillManagers.computeIfAbsent(objGuid, k -> new SkillManager(unit, this::getAllUnits));
        unitStatusEffectManagers.computeIfAbsent(objGuid, k -> new StatusEffectManager(unit));

        // 监听血/蓝变化，直接在 battle 线程内广播（避免 handler 里散落 broadcast 逻辑）
        unit.addListener(new UnitBroadcastListener(objGuid));

        try {
            unit.initialize();
        } catch (Exception e) {
            logger.error("registerUnit initialize failed: battleId={} unitId={}", battleId, objGuid, e);
        }

        // Hero 机器人：如果该 player 标记为 AI，则为其创建行为树并在 tick 内驱动输入。
        ensureRobotBehaviorTreeForHeroIfNeeded(unit);

        // 客户端 GOAppear：召唤物出生后，立即向“当前在视野内”的玩家定向发送 Appear。
        if (isSummon) {
            try {
                sendAppearForNewUnitToVisiblePlayers(unit, visibleSeedSnapshot);
            } catch (Exception e) {
                logger.debug("sendAppearForNewUnitToVisiblePlayers failed: battleId={} objGuid={}", battleId, objGuid, e);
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

        // 1) 先从世界移除（避免后续 tick/技能继续访问）
        GameUnit removed = units.remove(objGuid);

        // 2) 清理各种索引/管理器
        unitToSession.remove(objGuid);
        unitSkillManagers.remove(objGuid);
        unitStatusEffectManagers.remove(objGuid);
        unitMoveSyncStates.remove(objGuid);

        // 清理锁定目标（避免客户端继续锁一个已消失的 objguid）
        for (var e : playerLockedTargetObjGuid.entrySet()) {
            Long tar = e.getValue();
            if (tar != null && tar == objGuid) {
                playerLockedTargetObjGuid.remove(e.getKey(), tar);
            }
        }

        // 3) 同步客户端消失（只对“当前可见”的玩家发送）
        // 对齐 C++：如果该对象有 childSightObject，则 child 也随父对象一起消失。
        java.util.Set<Long> childSnapshot = cssSightMgr.getChildrenSnapshot(objGuid);
        if (childSnapshot != null && !childSnapshot.isEmpty()) {
            for (Long c : childSnapshot) {
                if (c != null && c > 0) {
                    cssSightMgr.unbindChild(c);
                }
            }
        }

        for (var e : playerVisibleObjGuids.entrySet()) {
            long playerGuid = e.getKey();
            java.util.Set<Long> visible = e.getValue();
            if (visible == null) {
                continue;
            }

            java.util.ArrayList<Long> toSend = new java.util.ArrayList<>();
            if (childSnapshot != null && !childSnapshot.isEmpty()) {
                for (Long c : childSnapshot) {
                    if (c != null && visible.remove(c)) {
                        cssSightMgr.onExternalVisibilityRemoved(playerGuid, c);
                        toSend.add(c);
                    }
                }
            }

            if (visible.remove(objGuid)) {
                cssSightMgr.onExternalVisibilityRemoved(playerGuid, objGuid);
                toSend.add(objGuid);
            }

            if (!toSend.isEmpty()) {
                sendDisappear(playerGuid, toSend);
            }
        }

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
                    battleId, objGuid, reason, removed != null, units.size());
        }
    }

    /**
     * 绑定 childSightObject：child 跟随 parent 的可见性变化联动出现/消失。
     *
     * 注意：当前阶段 child 仍复用 GOAppear/Disappear 的 objGuid 语义，
     * 因此 childObjGuid 对应的对象需要能在 {@link #units} 中被找到并可序列化。
     */
    public void bindChildSightObject(long parentObjGuid, long childObjGuid) {
        if (parentObjGuid <= 0 || childObjGuid <= 0) {
            return;
        }
        cssSightMgr.bindChild(parentObjGuid, childObjGuid);

        // 对齐 C++ AddChildSightObject：如果 parent 已在某些 watcher 视野内，则 child 立即对这些 watcher Appear。
        java.util.Set<Long> watchers = cssSightMgr.getWatchersForObject(parentObjGuid);
        if (watchers == null || watchers.isEmpty()) {
            return;
        }

        java.util.ArrayList<Long> single = new java.util.ArrayList<>(1);
        single.add(childObjGuid);
        for (Long watcherGuid : watchers) {
            if (watcherGuid == null || watcherGuid <= 0) {
                continue;
            }
            java.util.Set<Long> visible = playerVisibleObjGuids.get(watcherGuid);
            if (visible == null) {
                visible = playerVisibleObjGuids.computeIfAbsent(watcherGuid, k -> new java.util.HashSet<>());
            }
            if (visible.add(childObjGuid)) {
                cssSightMgr.onExternalVisibilityAdded(watcherGuid, childObjGuid);
                sendAppear(watcherGuid, single);
            }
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

        if (unit.isDead()) {
            long deathAt = unit.getDeathTime();
            if (deathAt <= 0) {
                return true;
            }
            return (nowMillis - deathAt) >= SUMMON_DESPAWN_DELAY_MS;
        }

        // 非正常状态：被 destroy 或失活也直接移除（防止残留占用视野）
        return unit.isDestroyed() || !unit.isActive();
    }

    /**
     * 召唤物出生后，向当前在视野内的玩家定向发送 GOAppear（并更新 playerVisibleObjGuids）。
     */
    private void sendAppearForNewUnitToVisiblePlayers(GameUnit unit, java.util.Set<Long> visibleSeedSnapshot) {
        if (unit == null || battleUnicastOutbound == null) {
            return;
        }
        long objGuid = unit.getObjectId();
        if (objGuid <= 0) {
            return;
        }
        if (!unit.isVisible()) {
            return;
        }
        if (playerToHeroObjGuid.isEmpty()) {
            return;
        }

        java.util.ArrayList<Long> single = new java.util.ArrayList<>(1);
        single.add(objGuid);

        for (var entry : playerToHeroObjGuid.entrySet()) {
            long playerGuid = entry.getKey();
            long heroObjGuid = entry.getValue() != null ? entry.getValue() : 0L;
            if (playerGuid <= 0 || heroObjGuid <= 0) {
                continue;
            }

            GameUnit observer = units.get(heroObjGuid);
            if (observer == null) {
                continue;
            }

            double range = getSightRange(observer);
            double r2 = range * range;

            double dx = unit.getPosX() - observer.getPosX();
            double dz = unit.getPosZ() - observer.getPosZ();
            double d2 = dx * dx + dz * dz;
            if (d2 > r2) {
                continue;
            }

            java.util.Set<Long> current = playerVisibleObjGuids.computeIfAbsent(playerGuid,
                    k -> (visibleSeedSnapshot != null ? new java.util.HashSet<>(visibleSeedSnapshot) : new java.util.HashSet<>()));

            if (current.add(objGuid)) {
                cssSightMgr.onExternalVisibilityAdded(playerGuid, objGuid);
                sendAppear(playerGuid, single);
            }
        }
    }

    private void broadcastHpChange(long objGuid, int hp, GSToGC.HPMPChangeReason reason) {
        if (battleOutbound == null || objGuid <= 0) {
            return;
        }
        GSToGC.HPChange msg = GSToGC.HPChange.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyHPChange)
                .setGuid(objGuid)
                .setHp(hp)
                .setReason(reason != null ? reason : GSToGC.HPMPChangeReason.NormalHurt)
                .build();
        battleOutbound.broadcast(battleId, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifyHPChange_VALUE);
    }

    private void broadcastMpChange(long objGuid, int mp, GSToGC.HPMPChangeReason reason) {
        if (battleOutbound == null || objGuid <= 0) {
            return;
        }
        GSToGC.MpChange msg = GSToGC.MpChange.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyMPChange)
                .setGuid(objGuid)
                .setMp(mp)
                .setReason(reason != null ? reason : GSToGC.HPMPChangeReason.SkillConsume)
                .build();
        battleOutbound.broadcast(battleId, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifyMPChange_VALUE);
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
            broadcastHpChange(objGuid, unit.getCurrentHealth(), GSToGC.HPMPChangeReason.NormalHurt);
        }

        @Override
        public void onHealthRestored(GameUnit unit, int amount) {
            if (unit == null) {
                return;
            }
            broadcastHpChange(objGuid, unit.getCurrentHealth(), GSToGC.HPMPChangeReason.RecoverHurt);
        }

        @Override
        public void onManaRestored(GameUnit unit, int amount) {
            if (unit == null) {
                return;
            }
            GSToGC.HPMPChangeReason reason = (amount < 0)
                    ? GSToGC.HPMPChangeReason.SkillConsume
                    : GSToGC.HPMPChangeReason.RecoverHurt;
            broadcastMpChange(objGuid, unit.getCurrentMana(), reason);
        }

        @Override
        public void onDead(GameUnit unit) {
            if (unit == null) {
                return;
            }
            broadcastHpChange(objGuid, 0, GSToGC.HPMPChangeReason.NormalHurt);
        }

        @Override
        public void onRevived(GameUnit unit) {
            if (unit == null) {
                return;
            }
            broadcastHpChange(objGuid, unit.getCurrentHealth(), GSToGC.HPMPChangeReason.RecoverHurt);
            broadcastMpChange(objGuid, unit.getCurrentMana(), GSToGC.HPMPChangeReason.RecoverHurt);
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
        if (objGuid <= 0) {
            return null;
        }
        return unitToSession.get(objGuid);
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

    public GameUnit getUnit(long objGuid) {
        return units.get(objGuid);
    }

    public java.util.Collection<GameUnit> getAllUnits() {
        return units.values();
    }

    public SkillManager getSkillManager(long objGuid) {
        return unitSkillManagers.get(objGuid);
    }

    public StatusEffectManager getStatusEffectManager(long objGuid) {
        return unitStatusEffectManagers.get(objGuid);
    }

    public Long resolvePlayerGuidByHeroObjGuid(long heroObjGuid) {
        return heroObjGuidToPlayerGuid.get(heroObjGuid);
    }

    public void setLockedTarget(long playerGuid, long targetObjGuid) {
        if (playerGuid <= 0) {
            return;
        }
        if (targetObjGuid <= 0) {
            playerLockedTargetObjGuid.remove(playerGuid);
        } else {
            playerLockedTargetObjGuid.put(playerGuid, targetObjGuid);
        }
    }

    public Long getLockedTarget(long playerGuid) {
        return playerLockedTargetObjGuid.get(playerGuid);
    }
    
    public int getMaxPlayers() {
        return maxPlayers;
    }
    
    public List<BattlePlayer> getPlayers() {
        return new ArrayList<>(players.values());
    }
    
    public int getQueueSize() {
        return messageQueue.size();
    }
    
    public boolean isRunning() {
        return running.get();
    }
    
    public Thread getProcessingThread() {
        return processingThread;
    }
}