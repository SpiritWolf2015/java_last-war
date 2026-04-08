package com.gzc.just.play.last.war.centralserver.service;

import com.gzc.just.play.last.war.centralserver.user.model.User;
import com.gzc.just.play.last.war.common.net.NetUtils;

import com.gzc.just.play.last.war.protobuf.cs.cstogs.CSToGS;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.protobuf.gc.gctocs.GCToCS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.gzc.just.play.last.war.common.thread.VirtualExecutors;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;

import java.util.ArrayList;


import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;


/**
 * 匹配服务
 * 负责处理玩家匹配逻辑
 */
@Service("central-matchmakingService")
public class MatchmakingService {
    private static final Logger logger = LoggerFactory.getLogger(MatchmakingService.class);
    private static final int DEFAULT_MAP_ID = 1002;

    /**
     * all-in-one/单 Gate 环境下，CS 需要在 CreateBattle 下发中带上 GSID，
     * Scene 才能用 (gsid, nsid) 解析 guid 并接受 EnterBattle。
     */
    @Value("${gate.server.id:1}")
    private int defaultGateServerId;
    
    // 等待匹配的玩家队列
    private final Map<Long, PlayerQueueInfo> waitingPlayers = new ConcurrentHashMap<>();
    
    // nsid -> playerId 映射
    private final Map<Integer, Long> nsidToPlayerMap = new ConcurrentHashMap<>();
    
    // nsid -> Gate ChannelHandlerContext 映射
    private final Map<Integer, ChannelHandlerContext> nsidToGateCtx = new ConcurrentHashMap<>();
    
    // 战斗 ID 生成器
    private final AtomicLong battleIdGenerator = new AtomicLong(System.currentTimeMillis());

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.gzc.just.play.last.war.centralserver.battle.BattleManager battleManager;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private UserStatusService userStatusService;

    // 定时匹配任务（虚拟线程版，禁止使用 Spring 的定时注解）


    private final ScheduledExecutorService scheduler = VirtualExecutors.newVirtualScheduledExecutor("central-matchmaking");
    private ScheduledFuture<?> matchingTask;

    @PostConstruct
    public void init() {
        matchingTask = scheduler.scheduleAtFixedRate(this::processMatching, 0, 2000, TimeUnit.MILLISECONDS);
    }

    @PreDestroy
    public void destroy() {
        if (matchingTask != null) {
            matchingTask.cancel(false);
            matchingTask = null;
        }
        scheduler.shutdownNow();
    }


    /**
     * 处理创建匹配队伍请求
     */
    public void handleCreateMatchTeam(int nsid, GCToCS.AskCreateMatchTeam msg, ChannelHandlerContext gateCtx) {
        int matchType = msg.getMatchtype();
        int mapId = msg.hasMapid() ? msg.getMapid() : DEFAULT_MAP_ID;

        Long userId = userStatusService != null ? userStatusService.resolveUserIdByNsid(nsid) : null;
        if (userId == null || userId <= 0) {
            logger.warn("Player nsid {} has no bound userId, reject create match team", nsid);
            sendAskRet(gateCtx, nsid, 8280, 3);
            return;
        }

        User user = userStatusService.getUserInfoObject(userId);
        if (user == null) {
            logger.warn("Bound user {} for nsid {} not found, reject create match team", userId, nsid);
            sendAskRet(gateCtx, nsid, 8280, 4);
            return;
        }
        
        // 存储 nsid 到 Gate 上下文的映射
        nsidToGateCtx.put(nsid, gateCtx);
        
        // 创建玩家队列信息
        PlayerQueueInfo playerInfo = new PlayerQueueInfo();
        playerInfo.setPlayerId(userId);
        playerInfo.setNsid(nsid);
        playerInfo.setPlayerName(resolvePlayerDisplayName(user, nsid));
        playerInfo.setLevel(Math.max(1, user.getLevel() != null ? user.getLevel() : 1));
        playerInfo.setMatchType(matchType);
        playerInfo.setMapId(mapId);
        playerInfo.setQueueTime(System.currentTimeMillis());
        playerInfo.setGateCtx(gateCtx);
        
        waitingPlayers.put(userId, playerInfo);
        nsidToPlayerMap.put(nsid, userId);
        
        logger.info("User {} (nsid {}) created match team, matchType={}, mapId={}", userId, nsid, matchType, mapId);
        
        // 发送成功响应
        sendAskRet(gateCtx, nsid, 8280, 0);
    }


    /**
     * 处理开始匹配请求
     */
    public void handleStartMatch(int nsid, GCToCS.AskStartMatch msg, ChannelHandlerContext gateCtx) {
        Long playerId = nsidToPlayerMap.get(nsid);
        if (playerId == null) {
            logger.warn("Player nsid {} not in match team, cannot start match", nsid);
            sendAskRet(gateCtx, nsid, 8284, 1); // 错误码 1: 未创建队伍
            return;
        }
        
        PlayerQueueInfo playerInfo = waitingPlayers.get(playerId);
        if (playerInfo == null) {
            logger.warn("Player nsid {} queue info not found", nsid);
            sendAskRet(gateCtx, nsid, 8284, 2); // 错误码 2: 队列信息丢失
            return;
        }
        
        playerInfo.setMatching(true);
        logger.info("Player nsid {} started matching", nsid);
        
        // 发送成功响应
        sendAskRet(gateCtx, nsid, 8284, 0);
    }

    /**
     * 处理停止匹配请求
     */
    public void handleStopMatch(int nsid, GCToCS.AskStopMatch msg, ChannelHandlerContext gateCtx) {
        Long playerId = nsidToPlayerMap.remove(nsid);
        if (playerId != null) {
            waitingPlayers.remove(playerId);
            logger.info("Player nsid {} stopped matching", nsid);
        }
        nsidToGateCtx.remove(nsid);
        sendAskRet(gateCtx, nsid, 8285, 0);
    }

    /**
     * 发送 AskRet 响应
     */
    private void sendAskRet(ChannelHandlerContext gateCtx, int nsid, int askId, int errorCode) {
        try {
            GSToGC.AskRet askRet = GSToGC.AskRet.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_GCAskRet)
                .setAskid(askId)
                .setErrorcode(errorCode)
                .build();
            
            CSToGS.OrderPostToGC.UserNetInfo userNetInfo = CSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                .setGcnid(nsid)
                .build();
            
            CSToGS.OrderPostToGC order = CSToGS.OrderPostToGC.newBuilder()
                .setMsgid(CSToGS.MsgID.eMsgToGSFromCS_OrderPostToGC)
                .addUsernetinfo(userNetInfo)
                .setOthermsgid(GSToGC.MsgID.eMsgToGCFromGS_GCAskRet_VALUE)
                .setOthermsg(askRet.toByteString())
                .build();
            
            NetUtils.sendMsg(gateCtx.channel(), 24581, order);
        } catch (Exception e) {
            logger.error("Failed to send AskRet", e);
        }
    }

    /**
     * 发送战斗基本信息给客户端
     */
    private void sendBattleBaseInfo(ChannelHandlerContext gateCtx, int nsid, long battleId, int mapId) {
        try {
            GSToGC.BattleBaseInfo battleInfo = GSToGC.BattleBaseInfo.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleBaseInfo)
                .setBattleid(battleId)
                .setMapid(mapId)
                .setIfReconnect(false)
                .build();
            
            CSToGS.OrderPostToGC.UserNetInfo userNetInfo = CSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                .setGcnid(nsid)
                .build();
            
            CSToGS.OrderPostToGC order = CSToGS.OrderPostToGC.newBuilder()
                .setMsgid(CSToGS.MsgID.eMsgToGSFromCS_OrderPostToGC)
                .addUsernetinfo(userNetInfo)
                .setOthermsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleBaseInfo_VALUE)
                .setOthermsg(battleInfo.toByteString())
                .build();
            
            NetUtils.sendMsg(gateCtx.channel(), 24581, order);
            logger.info("Sent BattleBaseInfo to nsid {}, battleId={}, mapId={}", nsid, battleId, mapId);
        } catch (Exception e) {
            logger.error("Failed to send BattleBaseInfo", e);
        }
    }
    
    /**
     * 添加玩家到匹配队列
     */
    public void addPlayerToQueue(long playerId, String playerName, int level) {
        PlayerQueueInfo playerInfo = new PlayerQueueInfo();
        playerInfo.setPlayerId(playerId);
        playerInfo.setPlayerName(playerName);
        playerInfo.setLevel(level);
        playerInfo.setQueueTime(System.currentTimeMillis());
        
        waitingPlayers.put(playerId, playerInfo);
        logger.info("Player {} (level {}) joined matchmaking queue", playerName, level);
    }
    
    /**
     * 从匹配队列移除玩家
     */
    public void removePlayerFromQueue(long playerId) {
        PlayerQueueInfo playerInfo = waitingPlayers.remove(playerId);
        if (playerInfo != null) {
            logger.info("Player {} left matchmaking queue", playerInfo.getPlayerName());
        }
    }
    
    /**
     * 开始匹配
     */
    public String startMatchmaking(long playerId, Map<String, Object> matchParams) {
        // 从参数中获取玩家信息
        String playerName = (String) matchParams.getOrDefault("playerName", "Player" + playerId);
        int level = (int) matchParams.getOrDefault("level", 1);
        
        // 添加到匹配队列
        addPlayerToQueue(playerId, playerName, level);
        
        // 生成匹配ID
        String matchId = "match_" + playerId + "_" + System.currentTimeMillis();
        logger.info("开始匹配: playerId={}, matchId={}", playerId, matchId);
        return matchId;
    }
    
    /**
     * 取消匹配
     */
    public boolean cancelMatchmaking(long playerId) {
        PlayerQueueInfo playerInfo = waitingPlayers.remove(playerId);
        if (playerInfo != null) {
            logger.info("Player {} canceled matchmaking", playerInfo.getPlayerName());
            return true;
        }
        return false;
    }
    
    /**
     * 获取匹配状态
     */
    public MatchmakingStatus getMatchmakingStatus(long playerId) {
        PlayerQueueInfo playerInfo = waitingPlayers.get(playerId);
        if (playerInfo == null) {
            return new MatchmakingStatus(false, 0, 0);
        }
        
        long waitTime = System.currentTimeMillis() - playerInfo.getQueueTime();
        return new MatchmakingStatus(true, waitingPlayers.size(), waitTime);
    }
    
    /**
     * 匹配状态
     */
    public static class MatchmakingStatus {
        private boolean isInQueue;
        private int queueSize;
        private long waitTime;
        
        public MatchmakingStatus(boolean isInQueue, int queueSize, long waitTime) {
            this.isInQueue = isInQueue;
            this.queueSize = queueSize;
            this.waitTime = waitTime;
        }
        
        // getters
        public boolean isInQueue() {
            return isInQueue;
        }
        
        public int getQueueSize() {
            return queueSize;
        }
        
        public long getWaitTime() {
            return waitTime;
        }
    }
    
    /**
     * 执行匹配逻辑
     */
    public void processMatching() {

        // 收集正在匹配的玩家
        List<PlayerQueueInfo> matchingPlayers = new ArrayList<>();
        for (PlayerQueueInfo player : waitingPlayers.values()) {
            if (player.isMatching()) {
                matchingPlayers.add(player);
            }
        }

        if (matchingPlayers.size() < 2) {
            return; // 至少需要2个玩家才能匹配
        }

        // 按地图分组匹配
        Map<Integer, List<PlayerQueueInfo>> mapGroups = new HashMap<>();
        for (PlayerQueueInfo player : matchingPlayers) {
            int mapId = player.getMapId();
            mapGroups.computeIfAbsent(mapId, k -> new ArrayList<>()).add(player);
        }

        // 尝试匹配
        for (Map.Entry<Integer, List<PlayerQueueInfo>> entry : mapGroups.entrySet()) {
            List<PlayerQueueInfo> group = entry.getValue();
            int mapId = entry.getKey();

            if (group.size() >= 2) {
                // 创建匹配结果
                List<PlayerQueueInfo> matchedPlayers = new ArrayList<>(group.subList(0, 2));
                boolean created = createBattle(matchedPlayers, mapId);

                // 仅当 SceneServer 成功接收 CreateBattle 后，才从队列中移除玩家
                if (created) {
                    for (PlayerQueueInfo player : matchedPlayers) {
                        waitingPlayers.remove(player.getPlayerId());
                        nsidToPlayerMap.remove(player.getNsid());
                    }
                    break; // 本轮只处理一组匹配
                }

                // SceneServer 还没就绪：保留在队列，下一轮再尝试
                break;
            }
        }
    }

    @org.springframework.beans.factory.annotation.Autowired
    private com.gzc.just.play.last.war.centralserver.connection.CentralServerConnector centralServerConnector;

    // 避免 all-in-one 启动初期重复刷屏
    private volatile long lastSceneNotReadyLogMs = 0L;

    /**
     * 创建战斗
     */
    private boolean createBattle(List<PlayerQueueInfo> players, int mapId) {
        if (players.size() < 2) {
            logger.warn("创建战斗时玩家数量不足: {}", players.size());
            return false;
        }

        var cm = centralServerConnector.getConnectionManager();
        if (!cm.hasServerConfig(com.gzc.just.play.last.war.common.connection.ServerConnectionManager.ServerType.SCENE_SERVER)) {
            long now = System.currentTimeMillis();
            if (now - lastSceneNotReadyLogMs > 5000) {
                lastSceneNotReadyLogMs = now;
                logger.warn("SceneServer not ready (no Nacos tcpReady instance yet), postpone createBattle, mapId={}, players={}",
                        mapId, players.stream().map(PlayerQueueInfo::getNsid).toList());
            }
            return false;
        }

        long battleId = battleIdGenerator.incrementAndGet();

        logger.info("createBattle: battleId={}, mapId={}, players={}",
                battleId, mapId, players.stream().map(PlayerQueueInfo::getNsid).toList());

        // 1. 发送 CreateBattle 到 SceneServer
        boolean sent = sendCreateBattleToScene(battleId, mapId, players);
        if (!sent) {
            return false;
        }

        registerBattleSnapshot(battleId, mapId, players);

        // 2. 向所有匹配的玩家发送 BattleBaseInfo

        for (PlayerQueueInfo player : players) {
            ChannelHandlerContext gateCtx = player.getGateCtx();
            if (gateCtx != null && gateCtx.channel().isActive()) {
                sendBattleBaseInfo(gateCtx, player.getNsid(), battleId, mapId);
            }
        }
        return true;
    }

    private boolean sendCreateBattleToScene(long battleId, int mapId, List<PlayerQueueInfo> players) {
        try {
            CSToSS.CreateBattle.Builder builder = CSToSS.CreateBattle.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_CreateBattle)
                .setBattleid(battleId)
                .setMapid(mapId)
                .setBattletype(CSToSS.CreateBattle.BattleType.eBattleType_Match);

            int seat = 0;
            for (PlayerQueueInfo player : players) {
                seat++;
                CSToSS.CreateBattle.CreateBattleUserInfo.Builder userBuilder = CSToSS.CreateBattle.CreateBattleUserInfo.newBuilder();

                CSToSS.SUserNetInfo netInfo = CSToSS.SUserNetInfo.newBuilder()
                    .setN32GSID(defaultGateServerId)
                    .setN32GCNSID(player.getNsid())
                    .build();

                userBuilder.setUsernetinfo(netInfo)
                    .setGuid(player.getPlayerId())
                    .setSeat(seat)
                    .setGrpID(seat) // 简单分配，每个人一组? 或者根据匹配逻辑分配队伍
                    .setNickName(player.getPlayerName())
                    .setVipLv(0) // 默认
                    .setIfAiRobot(false);

                // 设置队伍ID (GrpID)
                // 假设前一半是队1，后一半是队2
                userBuilder.setGrpID(resolveGroupIdBySeat(seat, players.size()));


                builder.addUserinfo(userBuilder);
            }

            boolean ok = centralServerConnector.getConnectionManager().trySendMsg(
                com.gzc.just.play.last.war.common.connection.ServerConnectionManager.ServerType.SCENE_SERVER,
                CSToSS.MsgId.eMsgToSSFromCS_CreateBattle_VALUE,
                builder.build()
            );

            if (ok) {
                logger.info("Sent CreateBattle to SceneServer: battleId={}", battleId);
            } else {
                logger.warn("Send CreateBattle to SceneServer failed (scene not connected yet): battleId={}", battleId);
            }

            return ok;

        } catch (Exception e) {
            logger.error("Failed to send CreateBattle to SceneServer", e);
            return false;
        }
    }

    private void registerBattleSnapshot(long battleId, int mapId, List<PlayerQueueInfo> players) {
        if (battleManager == null || players == null || players.isEmpty()) {
            return;
        }
        Map<Long, Integer> playerGroupIds = new HashMap<>();
        int seat = 0;
        for (PlayerQueueInfo player : players) {
            if (player == null || player.getPlayerId() <= 0) {
                continue;
            }
            seat++;
            playerGroupIds.put(player.getPlayerId(), resolveGroupIdBySeat(seat, players.size()));
        }
        battleManager.registerSceneBattle(
                battleId,
                "match-" + battleId,
                mapId,
                Math.max(1, players.size()),
                playerGroupIds);
    }

    private int resolveGroupIdBySeat(int seat, int playerCount) {
        return seat <= Math.max(1, playerCount / 2) ? 1 : 2;
    }

    private String resolvePlayerDisplayName(User user, int nsid) {
        if (user == null) {
            return "Player_" + nsid;
        }
        if (user.getNickname() != null && !user.getNickname().isBlank()) {
            return user.getNickname();
        }
        if (user.getUsername() != null && !user.getUsername().isBlank()) {
            return user.getUsername();
        }
        return "Player_" + nsid;
    }
    
    /**
     * 玩家队列信息
     */


    public static class PlayerQueueInfo {
        private long playerId;
        private int nsid;
        private String playerName;
        private int level;
        private int matchType;
        private int mapId;
        private long queueTime;
        private boolean matching;
        private ChannelHandlerContext gateCtx;
        
        // getters and setters
        public long getPlayerId() { return playerId; }
        public void setPlayerId(long playerId) { this.playerId = playerId; }
        
        public int getNsid() { return nsid; }
        public void setNsid(int nsid) { this.nsid = nsid; }
        
        public String getPlayerName() { return playerName; }
        public void setPlayerName(String playerName) { this.playerName = playerName; }
        
        public int getLevel() { return level; }
        public void setLevel(int level) { this.level = level; }
        
        public int getMatchType() { return matchType; }
        public void setMatchType(int matchType) { this.matchType = matchType; }
        
        public int getMapId() { return mapId; }
        public void setMapId(int mapId) { this.mapId = mapId; }
        
        public long getQueueTime() { return queueTime; }
        public void setQueueTime(long queueTime) { this.queueTime = queueTime; }
        
        public boolean isMatching() { return matching; }
        public void setMatching(boolean matching) { this.matching = matching; }
        
        public ChannelHandlerContext getGateCtx() { return gateCtx; }
        public void setGateCtx(ChannelHandlerContext gateCtx) { this.gateCtx = gateCtx; }
        
        public int getLevelGroup() {
            // 每10级为一个组
            return (level / 10) * 10;
        }
    }
}