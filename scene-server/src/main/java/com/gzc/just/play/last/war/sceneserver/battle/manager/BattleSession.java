package com.gzc.just.play.last.war.sceneserver.battle.manager;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.effect.StatusEffectManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitListener;
import com.gzc.just.play.last.war.sceneserver.skill.SkillManager;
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

    private static final Logger logger = LoggerFactory.getLogger(BattleSession.class);
    
    private final long battleId;
    private final String battleName;
    private final Thread processingThread;
    private final AtomicBoolean running;
    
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

    /** objguid -> 技能管理器（按战斗会话隔离）。 */
    private final ConcurrentHashMap<Long, SkillManager> unitSkillManagers = new ConcurrentHashMap<>();

    /** objguid -> 状态效果管理器（按战斗会话隔离）。 */
    private final ConcurrentHashMap<Long, StatusEffectManager> unitStatusEffectManagers = new ConcurrentHashMap<>();

    /** 英雄 objguid -> 玩家 guid（便于从单位反查玩家）。 */
    private final ConcurrentHashMap<Long, Long> heroObjGuidToPlayerGuid = new ConcurrentHashMap<>();

    /** 玩家 guid -> 锁定目标 objguid（对应 GCToSS.LockTar）。 */
    private final ConcurrentHashMap<Long, Long> playerLockedTargetObjGuid = new ConcurrentHashMap<>();
    
    // 战斗状态
    private volatile BattleState battleState = BattleState.PREPARING;

    // 消息处理器
    private volatile BattleMessageProcessor battleMessageProcessor;

    // 出站广播（GS->GC），用于 tick 内同步
    private volatile BattleOutbound battleOutbound;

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
        
        // 创建并启动专用的虚拟线程
        this.processingThread = Thread.ofVirtual()
                .name("BattleSession-" + battleId)
                .start(this::processBattleLogicLoop);

    }

    /**
     * 启动战斗会话
     */
    public void start() {
        running.set(true);
        battleState = BattleState.PREPARING;
        logger.info("Started battle session: {} ({}) in thread: {}", 
                   battleId, battleName, Thread.currentThread().getName());
    }
    
    /**
     * 停止战斗会话
     */
    public void stop() {
        running.set(false);
        battleState = BattleState.FINISHED;
        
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
        for (GameUnit unit : units.values()) {
            try {
                unit.processHeartbeat(nowMillis, deltaMillis);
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
            } catch (Exception e) {
                logger.error("[BATTLE_TICK] unit heartbeat failed: battleId={} unitId={}", battleId, unit != null ? unit.getObjectId() : 0, e);
            }
        }

        // 2) DEBUG 观测
        if (logger.isDebugEnabled() && (nowMillis - lastDebugLogMillis) >= 5000) {
            lastDebugLogMillis = nowMillis;
            logger.debug("[BATTLE_TICK] battleId={} ticks={} queueSize={} players={} units={}", battleId, tickCount, messageQueue.size(), players.size(), units.size());
        }
    }

    private void syncUnitMovementIfNeeded(GameUnit unit, long nowMillis) {
        if (unit == null || battleOutbound == null) {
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
                battleOutbound.broadcast(battleId, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectRunState_VALUE);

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
                battleOutbound.broadcast(battleId, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState_VALUE);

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

    public void setBattleMessageProcessor(BattleMessageProcessor battleMessageProcessor) {
        this.battleMessageProcessor = battleMessageProcessor;
    }

    public void setBattleOutbound(BattleOutbound battleOutbound) {
        this.battleOutbound = battleOutbound;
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

    public void registerUnit(GameUnit unit) {
        if (unit == null) {
            return;
        }
        long objGuid = unit.getObjectId();
        if (objGuid <= 0) {
            return;
        }

        units.put(objGuid, unit);
        unitSkillManagers.computeIfAbsent(objGuid, k -> new SkillManager(unit, this::getAllUnits));
        unitStatusEffectManagers.computeIfAbsent(objGuid, k -> new StatusEffectManager(unit));

        // 监听血/蓝变化，直接在 battle 线程内广播（避免 handler 里散落 broadcast 逻辑）
        unit.addListener(new UnitBroadcastListener(objGuid));

        try {
            unit.initialize();
        } catch (Exception e) {
            logger.error("registerUnit initialize failed: battleId={} unitId={}", battleId, objGuid, e);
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