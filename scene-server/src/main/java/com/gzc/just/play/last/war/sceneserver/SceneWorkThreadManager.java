package com.gzc.just.play.last.war.sceneserver;

import com.gzc.just.play.last.war.sceneserver.battle.BattleManager;
import com.gzc.just.play.last.war.sceneserver.config.SceneConfig;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerInfo;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.common.handler.VirtualThreadServerFramework;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.cs.CSToSS.CSToSS;
import com.gzc.just.play.last.war.protobuf.ss.SSToCS.SSToCS;
import com.google.protobuf.Message;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 场景服务器工作线程管理器
 * 对应C++的CSSWorkThreadMgr类，负责管理场景服务器的线程池和战斗逻辑处理
 */
@Component
public class SceneWorkThreadManager {
    private static final Logger logger = LoggerFactory.getLogger(SceneWorkThreadManager.class);
    
    @Autowired
    private SceneConfig sceneConfig;
    
    @Autowired
    private BattleManager battleManager;
    
    @Autowired
    private GateServerManager gateServerManager;
    
    @Value("${scene.server.id:1}")
    private int sceneServerId;
    
    @Value("${scene.server.thread.num:4}")
    private int threadNum;
    
    @Value("${scene.server.mini.battle.obj.num:100}")
    private int miniBattleObjNum;
    
    // 虚拟线程执行器，用于处理战斗逻辑
    private ExecutorService virtualThreadExecutor;
    
    // 战斗逻辑线程Actor，每个对应一个虚拟线程
    private ConcurrentHashMap<Integer, BattleLogicThreadActor> battleLogicThreadActors;
    
    // 线程ID到Actor的映射
    private ConcurrentHashMap<Long, BattleLogicThreadActor> threadIdToActorMap;
    
    // 系统初始化时间
    private Instant initTime;
    
    // 统计信息
    private AtomicLong runCounts = new AtomicLong(0);
    private AtomicLong lastReport = new AtomicLong(0);
    
    // 配置参数
    private long npcMaxLifeTime = 60000; // NPC最大生存时间
    private long battleFinishProtectTimeSpan = 60000; // 战斗结束保护时间
    private int maxStatisMsgToShow = 5; // 最大显示统计消息数
    private long msgStaticsInterval = 60000; // 消息统计间隔
    private boolean enableStatics = true; // 是否启用统计
    
    @PostConstruct
    public void init() {
        logger.info("Initializing SceneWorkThreadManager with threadNum: {}", threadNum);
        
        initTime = Instant.now();
        
        // 初始化虚拟线程执行器
        virtualThreadExecutor = Executors.newVirtualThreadPerTaskExecutor();
        
        // 初始化战斗逻辑线程Actor
        battleLogicThreadActors = new ConcurrentHashMap<>(threadNum);
        threadIdToActorMap = new ConcurrentHashMap<>();
        
        // 创建并启动战斗逻辑线程Actor
        for (int i = 0; i < threadNum; i++) {
            final int actorIndex = i; // 创建final副本供lambda使用
            BattleLogicThreadActor actor = new BattleLogicThreadActor(i, sceneConfig, battleManager);
            battleLogicThreadActors.put(i, actor);
            
            // 在虚拟线程中启动Actor
            CompletableFuture.runAsync(actor::start, virtualThreadExecutor)
                .thenAccept(v -> {
                    threadIdToActorMap.put(Thread.currentThread().threadId(), actor);
                    logger.debug("Started BattleLogicThreadActor {} in thread {}", actorIndex, Thread.currentThread().threadId());
                });
        }
        
        logger.info("SceneWorkThreadManager initialized successfully");
    }
    
    @PreDestroy
    public void destroy() {
        logger.info("Destroying SceneWorkThreadManager");
        
        // 停止所有战斗逻辑线程Actor
        battleLogicThreadActors.values().forEach(BattleLogicThreadActor::stop);
        
        // 关闭虚拟线程执行器
        if (virtualThreadExecutor != null && !virtualThreadExecutor.isShutdown()) {
            virtualThreadExecutor.shutdown();
        }
        
        logger.info("SceneWorkThreadManager destroyed");
    }
    
    /**
     * 获取负载最小的Actor
     */
    public BattleLogicThreadActor getMinLoadActor() {
        BattleLogicThreadActor minLoadActor = null;
        int minLoad = Integer.MAX_VALUE;
        
        for (BattleLogicThreadActor actor : battleLogicThreadActors.values()) {
            int currentLoad = actor.getPendingWorkNum();
            if (currentLoad < minLoad) {
                minLoad = currentLoad;
                minLoadActor = actor;
            }
        }
        
        return minLoadActor;
    }
    
    /**
     * 根据战斗ID获取对应的Actor
     */
    public BattleLogicThreadActor getActorByBattleId(long battleId) {
        // 使用简单的哈希算法将战斗ID分配到特定Actor
        int actorIndex = (int) (battleId % threadNum);
        return battleLogicThreadActors.get(actorIndex);
    }
    
    /**
     * 处理来自GateServer的消息
     */
    public void handleGSMessage(ChannelHandlerContext ctx, int messageId, byte[] messageData) {
        // 获取GateServer信息
        GateServerInfo gsInfo = gateServerManager.getGSInfoByChannelId(ctx.channel().id().asLongText());
        if (gsInfo == null) {
            logger.error("Cannot find GateServer info for channel: {}", ctx.channel().id());
            return;
        }
        
        // 将消息路由到适当的Actor处理
        BattleLogicThreadActor actor = getMinLoadActor();
        if (actor != null) {
            actor.submitGSMessage(gsInfo, messageId, messageData, ctx);
        } else {
            logger.error("No available BattleLogicThreadActor to handle message");
        }
    }
    
    /**
     * 处理来自CentralServer的消息
     */
    public void handleCSMessage(int messageId, byte[] messageData) {
        // 将消息路由到适当的Actor处理
        BattleLogicThreadActor actor = getMinLoadActor();
        if (actor != null) {
            actor.submitCSMessage(messageId, messageData);
        } else {
            logger.error("No available BattleLogicThreadActor to handle message");
        }
    }
    
    /**
     * 检查与CentralServer的连接
     */
    @Scheduled(fixedDelay = 5000) // 每5秒检查一次
    public void checkCSConnect() {
        // 实现与CentralServer的心跳检查
        // 这里简化处理，实际应该发送心跳消息并等待响应
        runCounts.incrementAndGet();
        
        // 可以在这里添加连接状态检查和重连逻辑
        if (runCounts.get() % 12 == 0) { // 每分钟记录一次
            logger.debug("CS connection check, run count: {}", runCounts.get());
        }
    }
    
    /**
     * 性能统计报告
     */
    @Scheduled(fixedDelay = 10000) // 每10秒报告一次
    public void profileReport() {
        if (!enableStatics) {
            return;
        }
        
        long currentTime = System.currentTimeMillis();
        long lastReportTime = lastReport.get();
        
        if (currentTime - lastReportTime >= msgStaticsInterval) {
            if (lastReport.compareAndSet(lastReportTime, currentTime)) {
                logger.info("Scene Server Performance Report:");
                logger.info("- Thread count: {}", threadNum);
                logger.info("- Total battles: {}", battleManager.getBattleCount());
                logger.info("- Total active players: {}", battleManager.getActivePlayerCount());
                
                // 报告各Actor负载情况
                for (int i = 0; i < threadNum; i++) {
                    BattleLogicThreadActor actor = battleLogicThreadActors.get(i);
                    if (actor != null) {
                        logger.info("- Actor {}: {} pending tasks", i, actor.getPendingWorkNum());
                    }
                }
            }
        }
    }
    
    /**
     * 发送消息到CentralServer
     */
    public void sendMsgToCS(Message message, int msgId) {
        try {
            // 通过GateServer转发到CentralServer
            gateServerManager.broadcastToAllGS(message.toByteArray(), msgId);
        } catch (Exception e) {
            logger.error("Failed to send message to CentralServer, msgId: {}", msgId, e);
        }
    }
    
    // Getter和Setter方法
    public int getSceneServerId() {
        return sceneServerId;
    }
    
    public int getThreadNum() {
        return threadNum;
    }
    
    public int getMiniBattleObjNum() {
        return miniBattleObjNum;
    }
    
    public long getNpcMaxLifeTime() {
        return npcMaxLifeTime;
    }
    
    public long getBattleFinishProtectTimeSpan() {
        return battleFinishProtectTimeSpan;
    }
    
    public Instant getInitTime() {
        return initTime;
    }
    
    public long getRunCounts() {
        return runCounts.get();
    }
    
    /**
     * 内部类：战斗逻辑线程Actor
     * 对应C++的BattleLogicThreadActor类
     */
    public static class BattleLogicThreadActor implements Runnable {
        private static final Logger logger = LoggerFactory.getLogger(BattleLogicThreadActor.class);
        
        private final int actorId;
        private final SceneConfig sceneConfig;
        private final BattleManager battleManager;
        
        // 消息队列，使用CompletableFuture实现的虚拟线程安全队列
        private final CompletableFuture<Void> messageQueue;
        private final AtomicLong pendingWorkNum = new AtomicLong(0);
        
        // Actor状态
        private volatile boolean running = false;
        
        public BattleLogicThreadActor(int actorId, SceneConfig sceneConfig, BattleManager battleManager) {
            this.actorId = actorId;
            this.sceneConfig = sceneConfig;
            this.battleManager = battleManager;
            this.messageQueue = CompletableFuture.completedFuture(null);
        }
        
        public void start() {
            running = true;
            logger.info("Starting BattleLogicThreadActor {}", actorId);
            run();
        }
        
        public void stop() {
            running = false;
            logger.info("Stopping BattleLogicThreadActor {}", actorId);
        }
        
        @Override
        public void run() {
            while (running) {
                try {
                    // 处理消息队列中的消息
                    messageQueue.thenRun(() -> {
                        try {
                            // 模拟消息处理
                            Thread.sleep(1);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            running = false;
                        }
                    }).join();
                } catch (Exception e) {
                    logger.error("Error in BattleLogicThreadActor {}", actorId, e);
                }
            }
        }
        
        /**
         * 提交来自GateServer的消息
         */
        public void submitGSMessage(GateServerInfo gsInfo, int messageId, byte[] messageData, ChannelHandlerContext ctx) {
            pendingWorkNum.incrementAndGet();
            
            messageQueue.thenRunAsync(() -> {
                try {
                    handleGSMessageInternal(gsInfo, messageId, messageData, ctx);
                } finally {
                    pendingWorkNum.decrementAndGet();
                }
            });
        }
        
        /**
         * 提交来自CentralServer的消息
         */
        public void submitCSMessage(int messageId, byte[] messageData) {
            pendingWorkNum.incrementAndGet();
            
            messageQueue.thenRunAsync(() -> {
                try {
                    handleCSMessageInternal(messageId, messageData);
                } finally {
                    pendingWorkNum.decrementAndGet();
                }
            });
        }
        
        /**
         * 内部处理来自GateServer的消息
         */
        private void handleGSMessageInternal(GateServerInfo gsInfo, int messageId, byte[] messageData, ChannelHandlerContext ctx) {
            // 根据消息类型处理不同的战斗逻辑
            switch (messageId) {
                case CSToSS.MsgId.eMsgToSSFromCS_OrderBeginNewBattle_VALUE:
                    // 处理创建战斗请求
                    break;
                case CSToSS.MsgId.eMsgToSSFromCS_NotifyUserInfo_VALUE:
                    // 处理用户信息通知
                    break;
                case CSToSS.MsgId.eMsgToSSFromCS_NotifyBattleStateChange_VALUE:
                    // 处理战斗状态变化
                    break;
                case CSToSS.MsgId.eMsgToSSFromCS_NotifyUserOffline_VALUE:
                    // 处理用户离线通知
                    break;
                default:
                    logger.warn("Unknown message type from GS: {}", messageId);
            }
        }
        
        /**
         * 内部处理来自CentralServer的消息
         */
        private void handleCSMessageInternal(int messageId, byte[] messageData) {
            // 根据消息类型处理不同的逻辑
            logger.debug("Processing CS message: {} in Actor {}", messageId, actorId);
            // 实现具体的消息处理逻辑
        }
        
        public int getPendingWorkNum() {
            return (int) pendingWorkNum.get();
        }
        
        public int getActorId() {
            return actorId;
        }
    }
}