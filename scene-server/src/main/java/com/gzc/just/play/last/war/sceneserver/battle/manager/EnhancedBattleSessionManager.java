package com.gzc.just.play.last.war.sceneserver.battle.manager;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession.BattleMessageProcessor;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.move.astar.NavMapManager;
import com.gzc.just.play.last.war.sceneserver.battle.system.GuideBattleEventRule;




import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS;
import com.google.protobuf.Message;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;


/**
 * 增强的战斗会话管理器
 * 使用虚拟线程为每个战斗创建独立的BattleSession
 * 对应C++的SSBattleMgr
 */
@Component
public class EnhancedBattleSessionManager {
    
    private static final Logger log = LoggerFactory.getLogger(EnhancedBattleSessionManager.class);

    @Autowired(required = false)
    private GateServerManager gateServerManager;

    private final BattleSessionRegistry sessionRegistry;
    private final BattleSessionRuntimeFactory runtimeFactory;

    @Autowired
    private NavMapManager navMapManager;

    
    /** 战斗ID生成器 */
    private static final AtomicLong battleIdGenerator = new AtomicLong(1000);
    
    /** 战斗ID到BattleSession的映射 */
    private final ConcurrentHashMap<Long, BattleSession> battleSessions = new ConcurrentHashMap<>();
    
    /** 战斗ID到BattleInfo的映射 */
    private final ConcurrentHashMap<Long, BattleInfo> battleInfos = new ConcurrentHashMap<>();
    
    /** 用户ID(=guid，稳定ID)到战斗ID的映射 */
    private final ConcurrentHashMap<Long, Long> userToBattle = new ConcurrentHashMap<>();

    private final ConcurrentHashMap<Long, UserNetInfo> guidToNetInfo = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, Long> netInfoToGuid = new ConcurrentHashMap<>();

    /** 战斗消息处理器（运行在战斗虚拟线程） */
    private BattleMessageProcessor battleMessageProcessor;

    
    // ==================== 心跳相关 ====================

    /** 最后心跳时间 */
    private long lastHeartbeatTime = System.currentTimeMillis();

    public EnhancedBattleSessionManager(BattleSessionRegistry sessionRegistry,
                                        BattleSessionRuntimeFactory runtimeFactory) {
        this.sessionRegistry = sessionRegistry;
        this.runtimeFactory = runtimeFactory;
    }


    /**
     * 使用指定战斗ID创建战斗会话（用于CS下发的CreateBattle）
     */
    public BattleInfo createBattleWithId(long battleId,
                                         BattleInfo.BattleType battleType,
                                         Integer mapId,
                                         Integer maxPlayers) {

        battleIdGenerator.updateAndGet(cur -> Math.max(cur, battleId));

        BattleInfo existingBattle = sessionRegistry.getBattleInfo(battleId);
        BattleSession existingSession = sessionRegistry.getBattleSession(battleId);
        if (existingBattle != null && existingSession != null) {
            runtimeFactory.refreshExistingRuntime(existingBattle,
                    existingSession,
                    battleType,
                    mapId,
                    maxPlayers,
                    battleMessageProcessor,
                    this::broadcastToBattle,
                    this::sendToUser);
            log.info("Refreshed existing battle runtime: battleId={}, type={}, mapId={}, thread={}",
                    battleId,
                    battleType,
                    mapId,
                    existingSession.getProcessingThread() != null ? existingSession.getProcessingThread().getName() : "N/A");
            return existingBattle;
        }

        if (existingSession != null) {
            try {
                existingSession.stop();
            } catch (Exception e) {
                log.warn("Stop stale session before recreate failed: battleId={}", battleId, e);
            }
        }
        if (existingBattle != null || existingSession != null) {
            sessionRegistry.unregisterBattle(battleId);
        }

        BattleSessionRuntimeFactory.BattleRuntime runtime = runtimeFactory.createStartedRuntime(
                battleId,
                battleType,
                mapId,
                maxPlayers,
                battleMessageProcessor,
                this::broadcastToBattle,
                this::sendToUser);

        BattleInfo battle = runtime.getBattleInfo();
        BattleSession battleSession = runtime.getBattleSession();
        sessionRegistry.registerBattle(battleId, battle, battleSession);

        log.info("Created new battle session: battleId={}, type={}, mapId={}, seed={}, thread={}",
                battleId, battleType, mapId, battleSession.getRandomSeed(), battleSession.getProcessingThread().getName());

        return battle;
    }

    
    /**
     * 获取战斗会话
     */

    public BattleSession getBattleSession(Long battleId) {
        return battleSessions.get(battleId);
    }

    /**
     * 获取或启用“引导/关卡事件受击规则”（脚本化分支）。
     */
    public GuideBattleEventRule ensureGuideBattleEventRule(Long battleId) {
        BattleSession session = getBattleSession(battleId);
        if (session == null) {
            return null;
        }
        return session.enableGuideBattleEventRule();
    }

    /**
     * 关卡事件：设置某英雄的无敌状态（对齐 C++ 引导脚本分支）。
     */
    public void setGuideHeroInvincible(Long battleId, long heroObjGuid, boolean invincible) {
        BattleSession session = getBattleSession(battleId);
        if (session == null) {
            return;
        }
        session.setGuideHeroInvincible(heroObjGuid, invincible);
    }

    /**
     * 关卡事件：允许某建筑可受击（对齐 C++ 引导脚本分支）。
     */
    public void allowGuideBuildingBeHurt(Long battleId, long buildingObjGuid) {
        BattleSession session = getBattleSession(battleId);
        if (session == null) {
            return;
        }
        session.allowGuideBuildingBeHurt(buildingObjGuid);
    }


    /**
     * 获取战斗信息
     */

    public BattleInfo getBattleInfo(Long battleId) {
        return sessionRegistry.getBattleInfo(battleId);
    }

    
    /**
     * 添加玩家到战斗
     */
    public boolean addPlayerToBattle(Long battleId, BattleUserInfo userInfo) {
        BattleInfo battle = getBattleInfo(battleId);
        BattleSession session = getBattleSession(battleId);
        
        if (battle == null || session == null) {
            log.warn("Battle or session does not exist: battleId={}", battleId);
            return false;
        }
        
        if (battle.isFull()) {
            log.warn("Battle is full: battleId={}", battleId);
            return false;
        }
        
        // 添加到BattleInfo
        battle.addBattleUser(userInfo);
        userToBattle.put(userInfo.getUserId(), battleId);
        
        // 添加到BattleSession
        session.addPlayer(userInfo.getUserId(), userInfo.getNickname());
        session.setPlayerIsAi(userInfo.getUserId(), Boolean.TRUE.equals(userInfo.getIsAI()));
        
        log.info("Player joined battle session: userId={}, battleId={}, playerCount={}, thread={}", 
                userInfo.getUserId(), battleId, battle.getPlayerCount(), session.getProcessingThread().getName());
        
        return true;
    }
    
    /**
     * 从战斗中移除玩家
     */
    public void removePlayerFromBattle(Long userId) {
        Long battleId = sessionRegistry.unbindUserFromBattle(userId);

        if (battleId == null) {
            return;
        }

        
        BattleInfo battle = getBattleInfo(battleId);
        BattleSession session = getBattleSession(battleId);
        
        if (battle != null) {
            battle.getBattleUsers().remove(userId);
        }
        
        if (session != null) {
            session.removePlayer(userId);
        }
        
        // 检查是否需要结束战斗
        if (battle != null && battle.getBattleUsers().isEmpty()) {
            endBattle(battleId);
        }
        
        log.info("Player left battle session: userId={}, battleId={}, playerCount={}", 
                userId, battleId, battle != null ? battle.getPlayerCount() : 0);
    }
    
    /**
     * 获取用户的战斗会话
     */
    public BattleSession getUserBattleSession(Long userId) {
        Long battleId = userToBattle.get(userId);
        return battleId != null ? getBattleSession(battleId) : null;
    }
    
    /**
     * 获取用户的战斗信息
     */
    public BattleInfo getUserBattleInfo(Long userId) {
        return sessionRegistry.getUserBattleInfo(userId);
    }


    private static long packNetInfoKey(int gateServerId, int gameClientNetId) {
        return (((long) gateServerId) << 32) | (gameClientNetId & 0xffffffffL);
    }

    /** 更新 guid -> (gsid,gcnid) 映射，并维护反向 netinfo -> guid 索引。 */
    public void updateUserNetInfo(long guid, int gateServerId, int gameClientNetId) {
        if (guid <= 0 || gateServerId <= 0 || gameClientNetId <= 0) {
            log.warn("updateUserNetInfo ignored invalid args: guid={}, gateServerId={}, gameClientNetId={}", guid, gateServerId, gameClientNetId);
            return;
        }

        UserNetInfo newInfo = new UserNetInfo(gateServerId, gameClientNetId);
        UserNetInfo oldInfo = guidToNetInfo.put(guid, newInfo);

        // 清理旧反向索引（防止 netinfo 漂移时留下脏数据）
        if (oldInfo != null) {
            netInfoToGuid.remove(packNetInfoKey(oldInfo.getGateServerId(), oldInfo.getGameClientNetId()), guid);
        }
        netInfoToGuid.put(packNetInfoKey(gateServerId, gameClientNetId), guid);
    }

    /** 清理 guid 的网络信息（对齐 C++ OnOffline/ClearNetInfo 语义）。 */
    public void clearUserNetInfo(long guid) {
        if (guid <= 0) {
            return;
        }
        UserNetInfo old = guidToNetInfo.remove(guid);
        if (old != null) {
            netInfoToGuid.remove(packNetInfoKey(old.getGateServerId(), old.getGameClientNetId()), guid);
        }
    }

    public UserNetInfo getUserNetInfo(long guid) {
        return guidToNetInfo.get(guid);
    }

    public Integer getUserGateServerId(long guid) {
        UserNetInfo info = guidToNetInfo.get(guid);
        return info != null ? info.getGateServerId() : null;
    }

    public Integer getUserGcNetId(long guid) {
        UserNetInfo info = guidToNetInfo.get(guid);
        return info != null ? info.getGameClientNetId() : null;
    }

    /** 通过 (gsid,gcnid) 反查 guid：用于把 Gate 转发的 nsid 路由回稳定 guid。 */
    public Long resolveGuidByNetInfo(int gateServerId, int gameClientNetId) {
        if (gateServerId <= 0 || gameClientNetId <= 0) {
            return null;
        }
        return netInfoToGuid.get(packNetInfoKey(gateServerId, gameClientNetId));
    }

    // ==================== 出站消息（GS->GC）路由 ====================

    /**
     * 按 guid -> (gsid,gcnid) 路由回包给单个用户。
     *
     * @return true 表示已成功投递到目标 Gate channel；false 表示路由信息缺失或 Gate 不可用。
     */
    public boolean sendToUser(long guid, int otherMsgId, byte[] payload) {
        if (guid <= 0 || otherMsgId <= 0) {
            return false;
        }
        if (payload == null) {
            payload = new byte[0];
        }
        if (gateServerManager == null) {
            return false;
        }

        UserNetInfo netInfo = getUserNetInfo(guid);
        if (netInfo == null || !netInfo.isValid()) {
            return false;
        }

        var gsInfo = gateServerManager.getGateServer(netInfo.getGateServerId());
        if (gsInfo == null || gsInfo.getChannel() == null || !gsInfo.getChannel().isActive()) {
            return false;
        }

        String msgStr = new String(payload, StandardCharsets.ISO_8859_1);
        var order = SSToGS.OrderPostToGC.newBuilder()
                .setMsgid(SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC)
                .addUsernetinfo(SSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                        .setGsid(netInfo.getGateServerId())
                        .setGcnid(netInfo.getGameClientNetId())
                        .build())
                .setOthermsgid(otherMsgId)
                .setOthermsg(msgStr)
                .build();

        gateServerManager.sendToGateServer(gsInfo.getChannel(),
                SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC_VALUE,
                order.toByteArray());
        return true;
    }

    /**
     * 广播到 battle 内所有用户（按 gsid 聚合，减少重复发包）。
     */
    public void broadcastToBattle(long battleId, Message msg, int otherMsgId) {
        if (battleId <= 0 || msg == null || otherMsgId <= 0) {
            return;
        }
        if (gateServerManager == null) {
            return;
        }

        BattleInfo battle = getBattleInfo(battleId);
        if (battle == null || battle.getBattleUsers() == null || battle.getBattleUsers().isEmpty()) {
            return;
        }

        String msgStr = new String(msg.toByteArray(), StandardCharsets.ISO_8859_1);

        Map<Integer, List<SSToGS.OrderPostToGC.UserNetInfo>> byGsid = new HashMap<>();
        int missingNetInfo = 0;

        for (BattleUserInfo u : battle.getBattleUsers().values()) {
            if (u == null) {
                continue;
            }
            long guid = u.getUserId();
            UserNetInfo netInfo = getUserNetInfo(guid);
            if (netInfo == null || !netInfo.isValid()) {
                missingNetInfo++;
                continue;
            }

            int gsid = netInfo.getGateServerId();
            int gcnid = netInfo.getGameClientNetId();

            byGsid.computeIfAbsent(gsid, k -> new ArrayList<>()).add(
                    SSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                            .setGsid(gsid)
                            .setGcnid(gcnid)
                            .build()
            );
        }

        int sentGsCount = 0;
        int sentGsUsers = 0;

        for (var entry : byGsid.entrySet()) {
            int gsid = entry.getKey();
            var users = entry.getValue();
            if (users == null || users.isEmpty()) {
                continue;
            }

            var gsInfo = gateServerManager.getGateServer(gsid);
            if (gsInfo == null || gsInfo.getChannel() == null || !gsInfo.getChannel().isActive()) {
                continue;
            }

            var order = SSToGS.OrderPostToGC.newBuilder()
                    .setMsgid(SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC)
                    .addAllUsernetinfo(users)
                    .setOthermsgid(otherMsgId)
                    .setOthermsg(msgStr)
                    .build();

            gateServerManager.sendToGateServer(gsInfo.getChannel(),
                    SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC_VALUE,
                    order.toByteArray());

            sentGsCount++;
            sentGsUsers += users.size();
        }

        if (otherMsgId == com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectRunState_VALUE
                || otherMsgId == com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState_VALUE) {
            log.debug("[BATTLE_MOVE_SYNC] broadcastToBattle: battleId={}, otherMsgId={}, usersTotal={}, gsTargets={}, gsUsers={}, missingNetInfo={}",
                    battleId, otherMsgId, battle.getBattleUsers().size(), sentGsCount, sentGsUsers, missingNetInfo);
        }
    }

    
    /**
     * 开始战斗
     */
    public boolean startBattle(Long battleId) {
        BattleInfo battle = getBattleInfo(battleId);
        BattleSession session = getBattleSession(battleId);
        
        if (battle == null || session == null) {
            return false;
        }
        
        if (battle.getStatus() != BattleInfo.BattleStatus.WAITING) {
            log.warn("Incorrect battle status: battleId={}, status={}", 
                    battleId, battle.getStatus());
            return false;
        }
        
        // 更新BattleInfo状态
        battle.setStatus(BattleInfo.BattleStatus.IN_PROGRESS);
        battle.setStartTime(System.currentTimeMillis());
        
        // 启动BattleSession战斗循环
        session.startBattle();
        
        log.info("Battle started: battleId={}, playerCount={}, thread={}", 
                battleId, battle.getPlayerCount(), session.getProcessingThread().getName());
        
        return true;
    }
    
    /**
     * 结束战斗
     */
    public void endBattle(Long battleId) {
        BattleInfo battle = getBattleInfo(battleId);
        BattleSession session = getBattleSession(battleId);
        
        if (battle == null && session == null) {
            return;
        }
        
        // 更新BattleInfo状态
        if (battle != null) {
            battle.setStatus(BattleInfo.BattleStatus.FINISHED);
            battle.setEndTime(System.currentTimeMillis());
            battle.setDuration(battle.getEndTime() - battle.getStartTime());
            
            // 移除所有玩家
            List<Long> playerIds = new ArrayList<>();
            for (BattleUserInfo user : battle.getBattleUsers().values()) {
                playerIds.add(user.getUserId());
            }
            playerIds.forEach(this::removePlayerFromBattle);
        }
        
        // 停止BattleSession
        if (session != null) {
            session.stop();
        }
        
        // 移除映射
        battleInfos.remove(battleId);
        battleSessions.remove(battleId);
        
        log.info("Battle ended: battleId={}, duration={}ms", 
                battleId, battle != null ? battle.getDuration() : 0);
    }
    
    /**
     * 提交战斗消息到对应的战斗会话（可携带 Netty ctx）
     */
    public boolean submitBattleMessage(Long battleId, Long userId, Integer messageId, byte[] messageBytes, ChannelHandlerContext ctx) {
        if (battleId == null || battleId <= 0) {
            log.warn("submitBattleMessage invalid battleId: battleId={}, userId={}, msgId={}", battleId, userId, messageId);
            return false;
        }

        // EnterBattle 是建立 user<->battle 映射的关键入口：不能依赖 userToBattle 预先存在。
        // 否则会出现：CreateBattle 未及时到达/映射未建立 -> EnterBattle 被拦截 -> 永远无法 joinBattle -> TrySelectHero 永远超时。
        boolean isEnterBattle = (messageId != null && messageId == GCToSS.MsgNum.eMsgToGSToSSFromGC_AskEnterBattle_VALUE);

        BattleSession session = getBattleSession(battleId);
        if (session == null) {
            if (isEnterBattle) {
                // 兜底创建占位 battle session，让 EnterBattle 能进 battle 线程完成 join/映射建立
                log.warn("EnterBattle received before CreateBattle, creating placeholder battle: battleId={}, userId={}", battleId, userId);
                try {
                    createBattleWithId(battleId, BattleInfo.BattleType.PVP, 1002, 10);
                } catch (Exception e) {
                    log.error("Failed to create placeholder battle for EnterBattle: battleId={}, userId={}", battleId, userId, e);
                    return false;
                }
                session = getBattleSession(battleId);
                if (session == null) {
                    log.error("Placeholder battle session still missing after creation: battleId={}, userId={}", battleId, userId);
                    return false;
                }
            } else {
                log.warn("Battle session does not exist: battleId={}, userId={}, msgId={}", battleId, userId, messageId);
                return false;
            }
        }

        // 除 EnterBattle 外的消息必须验证用户已在 battle 中
        if (!isEnterBattle) {
            Long trackedBattleId = sessionRegistry.getBattleIdByUser(userId);
            if (!Objects.equals(trackedBattleId, battleId)) {
                log.warn("User {} is not in battle {} (msgId={})", userId, battleId, messageId);
                return false;
            }
        }


        // 不再在“收包点”缓存 user->channel；路由必须依赖 guid->(gsid,gcnid) 映射（对齐 C++）。
        return session.submitMessage(userId, messageId, messageBytes, ctx);

    }

    public boolean submitBattleMessage(Long battleId, Long userId, Integer messageId, byte[] messageBytes) {
        return submitBattleMessage(battleId, userId, messageId, messageBytes, null);
    }

    /**
     * 根据用户ID自动路由到其所在战斗
     */
    public boolean submitPlayerMessageByUser(Long userId, Integer messageId, byte[] messageBytes, ChannelHandlerContext ctx) {
        Long battleId = sessionRegistry.getBattleIdByUser(userId);
        if (battleId == null) {
            log.warn("User {} is not in any battle", userId);
            return false;
        }
        return submitBattleMessage(battleId, userId, messageId, messageBytes, ctx);
    }


    
    /**
     * 获取活跃战斗数量
     */
    public int getActiveBattleCount() {
        return (int) battleInfos.values().stream()
                .filter(b -> b.getStatus() == BattleInfo.BattleStatus.IN_PROGRESS)
                .count();
    }

    public List<BattleInfo> getAllBattleInfos() {
        return new ArrayList<>(battleInfos.values());
    }

    public void setBattleMessageProcessor(BattleMessageProcessor processor) {
        this.battleMessageProcessor = processor;
        // 同步到现有战斗会话
        battleSessions.values().forEach(session -> session.setBattleMessageProcessor(processor));
    }

    
    /**
     * 获取总战斗数量
     */
    public int getTotalBattleCount() {
        return sessionRegistry.getTotalBattleCount();
    }

    
    /**
     * 处理心跳
     */
    public void onHeartbeat() {
        long currentTime = System.currentTimeMillis();
        this.lastHeartbeatTime = currentTime;
        
        // 更新每个战斗的心跳时间
        for (BattleInfo battle : battleInfos.values()) {
            battle.setHeartBeatTime(currentTime);
        }
        
        // 检查超时战斗
        checkTimeoutBattles();
    }
    
    /**
     * 检查超时战斗
     */
    private void checkTimeoutBattles() {
        long currentTime = System.currentTimeMillis();
        long timeoutThreshold = 5 * 60 * 1000; // 5 minutes
        
        List<Long> timeoutBattles = new ArrayList<>();
        
        for (BattleInfo battle : battleInfos.values()) {
            if (battle.getStatus() == BattleInfo.BattleStatus.WAITING) {
                if (currentTime - battle.getStartTime() > timeoutThreshold) {
                    timeoutBattles.add(battle.getBattleId());
                }
            }
        }
        
        for (Long battleId : timeoutBattles) {
            log.warn("Battle timeout, auto-end: battleId={}", battleId);
            endBattle(battleId);
        }
    }
    
    /**
     * 获取所有活跃战斗列表
     */
    public List<BattleInfo> getActiveBattles() {
        return new ArrayList<>(battleInfos.values());
    }
    
    /**
     * 获取玩家的战斗信息
     */
    public BattleUserInfo getPlayerBattleInfo(Long userId) {
        BattleInfo battle = getUserBattleInfo(userId);
        if (battle == null) {
            return null;
        }
        
        return battle.getBattleUsers().get(userId);
    }
    
    /**
     * 更新玩家战斗信息
     */
    public void updatePlayerBattleInfo(Long userId, BattleUserInfo userInfo) {
        BattleInfo battle = getUserBattleInfo(userId);
        if (battle != null) {
            battle.getBattleUsers().put(userId, userInfo);
        }
    }
    
    /**
     * 清除所有战斗数据（仅用于测试或关闭）
     */
    public void clearAllBattles() {
        // 停止所有战斗会话
        for (BattleSession session : sessionRegistry.getBattleSessions()) {
            try {
                session.stop();
            } catch (Exception e) {
                log.error("Error stopping battle session", e);
            }
        }

        // 清除所有映射
        sessionRegistry.clearBattleMappings();
        guidToNetInfo.clear();
        netInfoToGuid.clear();


        log.info("Cleared all battle data and sessions");

    }
    
    /**
     * 获取性能统计
     */
    public Map<String, Object> getPerformanceStats() {
        Map<String, Object> stats = new HashMap<>();
        stats.put("totalBattles", getTotalBattleCount());
        stats.put("activeBattles", getActiveBattleCount());
        stats.put("totalPlayers", sessionRegistry.getTrackedPlayerCount());

        // 计算每个战斗的总队列大小
        int totalQueueSize = 0;
        for (BattleSession session : sessionRegistry.getBattleSessions()) {
            totalQueueSize += session.getQueueSize();
        }

        stats.put("totalQueueSize", totalQueueSize);
        
        return stats;
    }
}