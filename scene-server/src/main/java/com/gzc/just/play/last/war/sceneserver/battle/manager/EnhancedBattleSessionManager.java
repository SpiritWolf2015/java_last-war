package com.gzc.just.play.last.war.sceneserver.battle.manager;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession.BattleMessageProcessor;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerInfo;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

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
    
    /** 战斗ID生成器 */
    private static final AtomicLong battleIdGenerator = new AtomicLong(1000);
    
    /** 战斗ID到BattleSession的映射 */
    private final ConcurrentHashMap<Long, BattleSession> battleSessions = new ConcurrentHashMap<>();
    
    /** 战斗ID到BattleInfo的映射 */
    private final ConcurrentHashMap<Long, BattleInfo> battleInfos = new ConcurrentHashMap<>();
    
    /** 用户ID(=guid，稳定ID)到战斗ID的映射 */
    private final ConcurrentHashMap<Long, Long> userToBattle = new ConcurrentHashMap<>();

    /**
     * Scene 侧的用户网络信息表：对齐 C++ 的 guid -> (gsid,gcnid)
     * - guid：稳定用户标识
     * - gsid：GateServerId
     * - gcnid：Gate 上的 GC session id（nsid）
     *
     * 需要在 OneUserOnline/Offline、NotifyUsetNetInfoChange 等事件中更新。
     */
    public static final class UserNetInfo {
        private final int gsid;
        private final int gcnid;

        public UserNetInfo(int gsid, int gcnid) {
            this.gsid = gsid;
            this.gcnid = gcnid;
        }

        public int getGsid() {
            return gsid;
        }

        public int getGcnid() {
            return gcnid;
        }

        public boolean isValid() {
            return gsid > 0 && gcnid > 0;
        }

        @Override
        public String toString() {
            return "UserNetInfo{" + "gsid=" + gsid + ", gcnid=" + gcnid + '}';
        }
    }

    private final ConcurrentHashMap<Long, UserNetInfo> guidToNetInfo = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, Long> netInfoToGuid = new ConcurrentHashMap<>();

    /** 等待中的战斗队列 */
    private final Queue<BattleInfo> waitingBattles = new LinkedList<>();


    /** 战斗消息处理器（运行在战斗虚拟线程） */
    private BattleMessageProcessor battleMessageProcessor;
    
    // ==================== 心跳相关 ====================

    /** 最后心跳时间 */
    private long lastHeartbeatTime = System.currentTimeMillis();
    
    /**
     * 创建新的战斗会话
     */
    public BattleInfo createBattle(BattleInfo.BattleType battleType, 
                                   Integer mapId, 
                                   Integer maxPlayers) {
        // 生成战斗ID
        long battleId = battleIdGenerator.incrementAndGet();
        return createBattleWithId(battleId, battleType, mapId, maxPlayers);
    }

    /**
     * 使用指定战斗ID创建战斗会话（用于CS下发的CreateBattle）
     */
    public BattleInfo createBattleWithId(long battleId,
                                         BattleInfo.BattleType battleType,
                                         Integer mapId,
                                         Integer maxPlayers) {
        // 确保生成器不回退
        battleIdGenerator.updateAndGet(cur -> Math.max(cur, battleId));

        // 创建BattleInfo
        BattleInfo battle = new BattleInfo();
        battle.setBattleId(battleId);
        battle.setStatus(BattleInfo.BattleStatus.WAITING);
        battle.setBattleType(battleType);
        battle.setMapId(mapId);
        battle.setMaxPlayers(maxPlayers);
        battle.setStartTime(System.currentTimeMillis());
        battle.setHeartBeatTime(System.currentTimeMillis());
        
        // 创建BattleSession，为每个战斗分配独立的虚拟线程
        String battleName = String.format("Battle-%d-%s-%d", battleId, battleType, mapId);
        BattleSession battleSession = new BattleSession(battleId, battleName);
        if (battleMessageProcessor != null) {
            battleSession.setBattleMessageProcessor(battleMessageProcessor);
        }
        battleSession.start();
        
        // 存储到映射表
        battleSessions.put(battleId, battleSession);
        battleInfos.put(battleId, battle);

        
        log.info("Created new battle session: battleId={}, type={}, mapId={}, thread={}", 
                battleId, battleType, mapId, battleSession.getProcessingThread().getName());
        
        return battle;
    }
    
    /**
     * 获取战斗会话
     */

    public BattleSession getBattleSession(Long battleId) {
        return battleSessions.get(battleId);
    }
    
    /**
     * 获取战斗信息
     */
    public BattleInfo getBattleInfo(Long battleId) {
        return battleInfos.get(battleId);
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
        
        log.info("Player joined battle session: userId={}, battleId={}, playerCount={}, thread={}", 
                userInfo.getUserId(), battleId, battle.getPlayerCount(), session.getProcessingThread().getName());
        
        return true;
    }
    
    /**
     * 从战斗中移除玩家
     */
    public void removePlayerFromBattle(Long userId) {
        Long battleId = userToBattle.remove(userId);
        if (battleId == null) {
            return;
        }

        
        BattleInfo battle = getBattleInfo(battleId);
        BattleSession session = getBattleSession(battleId);
        
        if (battle != null) {
            battle.getBattleUsers().removeIf(u -> u.getUserId().equals(userId));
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
        Long battleId = userToBattle.get(userId);
        return battleId != null ? getBattleInfo(battleId) : null;
    }

    private static long packNetInfoKey(int gsid, int gcnid) {
        return (((long) gsid) << 32) | (gcnid & 0xffffffffL);
    }

    /** 更新 guid -> (gsid,gcnid) 映射，并维护反向 netinfo -> guid 索引。 */
    public void updateUserNetInfo(long guid, int gsid, int gcnid) {
        if (guid <= 0 || gsid <= 0 || gcnid <= 0) {
            log.warn("updateUserNetInfo ignored invalid args: guid={}, gsid={}, gcnid={}", guid, gsid, gcnid);
            return;
        }

        UserNetInfo newInfo = new UserNetInfo(gsid, gcnid);
        UserNetInfo oldInfo = guidToNetInfo.put(guid, newInfo);

        // 清理旧反向索引（防止 netinfo 漂移时留下脏数据）
        if (oldInfo != null) {
            netInfoToGuid.remove(packNetInfoKey(oldInfo.getGsid(), oldInfo.getGcnid()), guid);
        }
        netInfoToGuid.put(packNetInfoKey(gsid, gcnid), guid);
    }

    /** 清理 guid 的网络信息（对齐 C++ OnOffline/ClearNetInfo 语义）。 */
    public void clearUserNetInfo(long guid) {
        if (guid <= 0) {
            return;
        }
        UserNetInfo old = guidToNetInfo.remove(guid);
        if (old != null) {
            netInfoToGuid.remove(packNetInfoKey(old.getGsid(), old.getGcnid()), guid);
        }
    }

    public UserNetInfo getUserNetInfo(long guid) {
        return guidToNetInfo.get(guid);
    }

    public Integer getUserGateServerId(long guid) {
        UserNetInfo info = guidToNetInfo.get(guid);
        return info != null ? info.getGsid() : null;
    }

    public Integer getUserGcNetId(long guid) {
        UserNetInfo info = guidToNetInfo.get(guid);
        return info != null ? info.getGcnid() : null;
    }

    /** 通过 (gsid,gcnid) 反查 guid：用于把 Gate 转发的 nsid 路由回稳定 guid。 */
    public Long resolveGuidByNetInfo(int gsid, int gcnid) {
        if (gsid <= 0 || gcnid <= 0) {
            return null;
        }
        return netInfoToGuid.get(packNetInfoKey(gsid, gcnid));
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
            for (BattleUserInfo user : battle.getBattleUsers()) {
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
            if (!userToBattle.getOrDefault(userId, -1L).equals(battleId)) {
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
        Long battleId = userToBattle.get(userId);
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
        return battleInfos.size();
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
        
        for (BattleUserInfo user : battle.getBattleUsers()) {
            if (user.getUserId().equals(userId)) {
                return user;
            }
        }
        
        return null;
    }
    
    /**
     * 更新玩家战斗信息
     */
    public void updatePlayerBattleInfo(Long userId, BattleUserInfo userInfo) {
        BattleInfo battle = getUserBattleInfo(userId);
        if (battle != null) {
            for (int i = 0; i < battle.getBattleUsers().size(); i++) {
                if (battle.getBattleUsers().get(i).getUserId().equals(userId)) {
                    battle.getBattleUsers().set(i, userInfo);
                    break;
                }
            }
        }
    }
    
    /**
     * 清除所有战斗数据（仅用于测试或关闭）
     */
    public void clearAllBattles() {
        // 停止所有战斗会话
        for (BattleSession session : battleSessions.values()) {
            try {
                session.stop();
            } catch (Exception e) {
                log.error("Error stopping battle session", e);
            }
        }
        
        // 清除所有映射
        battleSessions.clear();
        battleInfos.clear();
        userToBattle.clear();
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
        stats.put("totalPlayers", userToBattle.size());
        
        // 计算每个战斗的总队列大小
        int totalQueueSize = 0;
        for (BattleSession session : battleSessions.values()) {
            totalQueueSize += session.getQueueSize();
        }
        stats.put("totalQueueSize", totalQueueSize);
        
        return stats;
    }
}