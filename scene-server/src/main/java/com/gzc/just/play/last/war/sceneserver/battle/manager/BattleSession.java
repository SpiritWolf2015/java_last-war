package com.gzc.just.play.last.war.sceneserver.battle.manager;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.effect.BattleEffectManager;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.effect.StatusEffectManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillManager;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitListener;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffectFactory;
import com.gzc.just.play.last.war.sceneserver.skill.SkillManager;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.battle.system.MovementSyncSystem;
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

    /**
     * battle 内统一随机源（用于暴击/闪避/概率触发等）。
     * <p>
     * 说明：为支持回放/对照复现，seed 会被记录，可通过 {@link #setRandomSeed(long)} 固定。
     */
    private final Random rng;

    /** 记录 seed 便于日志与回放。 */
    private volatile long randomSeed;

    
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

        // 默认 seed：以 battleId + creationTime 混合，确保同 battle 内随机序列稳定且不同 battle 尽量分离。
        this.randomSeed = mixRandomSeed(battleId, creationTime);
        this.rng = new Random(this.randomSeed);
    }

    private static long mixRandomSeed(long battleId, long creationTimeMillis) {
        long x = battleId;
        x ^= (creationTimeMillis + 0x9e3779b97f4a7c15L);
        x ^= (x >>> 30);
        x *= 0xbf58476d1ce4e5b9L;
        x ^= (x >>> 27);
        x *= 0x94d049bb133111ebL;
        x ^= (x >>> 31);
        return x;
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
     * @param messageContext 消息上下文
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



                // 3) 移动同步（RunningState/FreeState）
                movementSyncSystem.syncIfNeeded(unit, nowMillis);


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

        // 4) 被动技能心跳（对齐 C++ CSSPassiveSkillMgr::OnHeartBeat）
        try {
            passiveSkillManager.tick(nowMillis, (int) deltaMillis);
        } catch (Exception e) {
            logger.debug("[BATTLE_PASSIVE] tick failed: battleId={} now={}", battleId, nowMillis, e);
        }

        // 5) 效果心跳（对齐 C++ CSSEffectMgr::OnHeartBeat）

        // 说明：Skill 仅负责创建效果实例；效果的 begin/update/end 由 battle 级 EffectMgr 统一调度。
        try {
            effectManager.tick(nowMillis, (int) deltaMillis);
        } catch (Exception e) {
            logger.debug("[BATTLE_EFFECT] tick failed: battleId={} now={}", battleId, nowMillis, e);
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
        if (shouldEnqueueToBattleThread()) {
            submitCommand(s -> s.bindPlayerHeroObjGuid(playerId, heroObjGuid));
            return;
        }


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




        // 召唤物需要“即时入场”：用添加前的快照作为视野初始化种子，避免误判为已可见。
        boolean isSummon = isSummonUnit(unit);
        java.util.Set<Long> visibleSeedSnapshot = isSummon ? unitRegistry.snapshotUnitIds() : null;

        // 注册到战斗世界（附带技能/状态管理器初始化 + unit->session 反查绑定）
        unitRegistry.registerUnit(unit, new UnitBroadcastListener(objGuid));


        // Hero 机器人：如果该 player 标记为 AI，则为其创建行为树并在 tick 内驱动输入。
        robotAiSystem.ensureRobotBehaviorTreeForHeroIfNeeded(unit);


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
        return UnitRegistry.getSessionByUnitId(objGuid);
    }

    /** battle 内统一随机源（用于概率触发/暴击/闪避等）。 */
    public Random getRandom() {
        return rng;
    }

    public long getRandomSeed() {
        return randomSeed;
    }

    /**
     * 设置 battle 随机种子（回放/对照测试用）。
     * <p>
     * 注意：应在 battle start 之前调用以避免“半程换 seed”导致结果不一致。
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
        if (effect == null) {
            return;
        }
        if (shouldEnqueueToBattleThread()) {
            submitCommand(s -> s.addEffect(effect, nowMillis));
            return;
        }
        effectManager.addEffect(effect, nowMillis);
    }

    /**
     * 对齐 C++ `CSSEffectMgr::AddEffectsFromCfg`：通过 effectId 列表展开并创建效果实例。
     * <p>
     * 说明：当前 Java 版做“最小闭环”的链式展开能力：
     * - effectId -> EffectConfig 查表（由 {@link SkillConfigManager} 维护索引）
     * - 逐个创建 {@link SkillEffect} 并交给 {@link BattleEffectManager} 统一调度
     */
    public void addEffectsFromCfg(List<Integer> effectIds, GameUnit caster, List<GameUnit> targets, long nowMillis) {
        addEffectsFromCfg(effectIds, caster, targets, nowMillis, 8);
    }

    private void addEffectsFromCfg(List<Integer> effectIds, GameUnit caster, List<GameUnit> targets, long nowMillis, int depth) {
        if (effectIds == null || effectIds.isEmpty()) {
            return;
        }
        if (depth <= 0) {
            return;
        }
        if (shouldEnqueueToBattleThread()) {
            int nextDepth = depth - 1;
            submitCommand(s -> s.addEffectsFromCfg(effectIds, caster, targets, nowMillis, nextDepth));
            return;
        }

        SkillConfigManager cfgMgr = SkillConfigManager.getInstance();
        List<SkillEffect> createdThisCall = new ArrayList<>();

        for (Integer idObj : effectIds) {
            int effectId = (idObj != null) ? idObj : 0;
            if (effectId <= 0) {
                continue;
            }

            EffectConfig cfg = cfgMgr.getEffectConfig(effectId);
            if (cfg == null) {
                continue;
            }

            SkillEffect effect = SkillEffectFactory.createEffect(cfg, caster, targets != null ? targets : java.util.Collections.emptyList(), nowMillis);
            if (effect == null) {
                continue;
            }

            if (effect.getUniqueId() == 0) {
                effect.setUniqueId(nextUniqueEffectId());
            }

            // 依赖效果：在本次展开里做最小的绑定（对齐 C++ StopDependedEffect 语义）。
            int newEffectModelId = cfg.getEffectId();
            for (SkillEffect existed : createdThisCall) {
                if (existed == null || existed.getConfig() == null) {
                    continue;
                }
                if (existed.getConfig().isDependentEffect(newEffectModelId)) {
                    existed.addDependentEffect(effect);
                }
            }

            createdThisCall.add(effect);
            addEffect(effect, nowMillis);
        }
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