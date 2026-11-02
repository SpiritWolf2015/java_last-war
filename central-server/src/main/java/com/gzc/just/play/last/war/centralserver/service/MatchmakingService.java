package com.gzc.just.play.last.war.centralserver.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.gzc.just.play.last.war.centralserver.config.MapLogicCfgManager;
import com.gzc.just.play.last.war.centralserver.connection.SceneServerIdentity;
import com.gzc.just.play.last.war.centralserver.connection.SceneServerRegistry;
import com.gzc.just.play.last.war.centralserver.match.list.BattleMatchedHandler;
import com.gzc.just.play.last.war.centralserver.match.mgr.MatchMgr;
import com.gzc.just.play.last.war.centralserver.match.player.CsMatchPlayer;
import com.gzc.just.play.last.war.centralserver.match.team.EBattleMatchType;
import com.gzc.just.play.last.war.centralserver.match.team.MatchPlayer;
import com.gzc.just.play.last.war.centralserver.match.team.MatchTeam;
import com.gzc.just.play.last.war.centralserver.user.BattleType;
import com.gzc.just.play.last.war.centralserver.user.model.User;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.common.thread.VirtualExecutors;
import com.gzc.just.play.last.war.protobuf.cs.cstogs.CSToGS;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.protobuf.gc.gctocs.GCToCS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;

/**
 * 匹配服务
 * 负责处理玩家匹配逻辑
 */
@Service("central-matchmakingService")
public class MatchmakingService implements BattleMatchedHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(MatchmakingService.class);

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

    // 战斗 ID 由全局唯一发号器分配（对齐 C++ CCSBattleMgr::GenerateBattleID()），本类不再自带计数器
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.gzc.just.play.last.war.centralserver.battle.BattleIdGenerator battleIdGenerator;

    /** AI 机器人的 guid 基数与昵称前缀（CreateBattle 中 ifAiRobot=true 的座位） */
    private static final long AI_ROBOT_GUID_BASE = 900_000_000L;

    private static final String AI_ROBOT_NAME_PREFIX = "AI-";

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.gzc.just.play.last.war.centralserver.battle.BattleManager battleManager;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private UserStatusService userStatusService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private MapLogicCfgManager mapLogicCfgManager;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private MatchMgr matchMgr;

    /** nsid -> 匹配玩家：需跨请求保留 teamId 等匹配态 */
    private final Map<Integer, CsMatchPlayer> matchPlayers = new ConcurrentHashMap<>();

    // 定时匹配任务（虚拟线程版，禁止使用 Spring 的定时注解）

    private final ScheduledExecutorService scheduler =
        VirtualExecutors.newVirtualScheduledExecutor("central-matchmaking");

    private ScheduledFuture<?> matchingTask;

    @PostConstruct
    public void init() {
        matchingTask = scheduler.scheduleAtFixedRate(this::processMatching, 0, 2000, TimeUnit.MILLISECONDS);
        // 注册匹配达成回调：CCSMatchMgr::OnBattleMached 的移植实现在本类
        if (matchMgr != null) {
            matchMgr.setMatchedHandler(this);
        }
        // 驱动移植后的匹配列表判定（CCSMatchMgr::Update 的等价调度）
        scheduler.scheduleAtFixedRate(() -> {
            if (matchMgr != null) {
                matchMgr.update();
            }
        }, 0, 1000, TimeUnit.MILLISECONDS);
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
     * 处理创建匹配队伍请求。
     *
     * 已改为调用移植后的 CCSMatchMgr：队伍信息与 222/223 由 MatchTeam 下发。
     * 与 C++ OnMsgFromGC_AskCreateMatchTeam 一致，成功路径不下发 AskRet。
     */
    public void handleCreateMatchTeam(int nsid, GCToCS.AskCreateMatchTeam msg, ChannelHandlerContext gateCtx) {
        int matchType = msg.getMatchtype();
        int mapId = msg.hasMapid() ? msg.getMapid() : DEFAULT_MAP_ID;

        Long userId = userStatusService != null ? userStatusService.resolveUserIdByNsid(nsid) : null;
        if (userId == null || userId <= 0) {
            LOGGER.warn("Player nsid {} has no bound userId, reject create match team", nsid);
            sendAskRet(gateCtx, nsid, 8280, 3);
            return;
        }
        User user = userStatusService.getUserInfoObject(userId);
        if (user == null) {
            LOGGER.warn("Bound user {} for nsid {} not found, reject create match team", userId, nsid);
            sendAskRet(gateCtx, nsid, 8280, 4);
            return;
        }

        // 前置校验（移植 C++：matchtype 合法、mapid 有效、玩家未处于非空闲战斗态）
        EBattleMatchType type = EBattleMatchType.fromValue(matchType);
        if (type == EBattleMatchType.None || type == EBattleMatchType.Total) {
            LOGGER.warn("nsid {} invalid matchType={}, reject create match team", nsid, matchType);
            sendAskRet(gateCtx, nsid, 8280, 5);
            return;
        }
        if (mapLogicCfgManager == null || mapLogicCfgManager.getMapLogicCfg(mapId) == null) {
            LOGGER.warn("nsid {} invalid mapId={}, reject create match team", nsid, mapId);
            sendAskRet(gateCtx, nsid, 8280, 6);
            return;
        }
        CsMatchPlayer player = getOrCreateMatchPlayer(nsid, userId, user, gateCtx);
        // C++ OnMsgFromGC_AskCreateMatchTeam：GetBattleType() != eBattleType_Free 则拒绝
        BattleType battleType = player.getBattleInfo().getBattleType();
        if (battleType != BattleType.Free) {
            LOGGER.warn("nsid {} battleType={} not Free, reject create match team", nsid, battleType);
            sendAskRet(gateCtx, nsid, 8280, 7);
            return;
        }
        if (matchMgr == null) {
            LOGGER.error("MatchMgr unavailable, cannot create match team for nsid {}", nsid);
            sendAskRet(gateCtx, nsid, 8280, 8);
            return;
        }

        MatchTeam team = matchMgr.userCreateTeam(player, type, mapId);
        if (team == null) {
            LOGGER.warn("nsid {} create match team failed", nsid);
            sendAskRet(gateCtx, nsid, 8280, 9);
            return;
        }
        nsidToGateCtx.put(nsid, gateCtx);
        nsidToPlayerMap.put(nsid, userId);
        LOGGER.info("User {} (nsid {}) created match team, type={} mapId={} teamId={}", userId, nsid, type, mapId,
            team.getTeamId());
    }

    /**
     * 处理开始匹配请求（改为调用 CCSMatchMgr::TeamStartMatch）。
     */
    public void handleStartMatch(int nsid, GCToCS.AskStartMatch msg, ChannelHandlerContext gateCtx) {
        CsMatchPlayer player = matchPlayers.get(nsid);
        if (player == null || player.getMatchTeamId() == 0) {
            LOGGER.warn("Player nsid {} not in match team, cannot start match", nsid);
            sendAskRet(gateCtx, nsid, 8284, 1);
            return;
        }
        if (matchMgr == null) {
            LOGGER.error("MatchMgr unavailable, cannot start match for nsid {}", nsid);
            sendAskRet(gateCtx, nsid, 8284, 3);
            return;
        }
        MatchMgr.TeamStartMatchResult result = matchMgr.teamStartMatch(player);
        if (result != MatchMgr.TeamStartMatchResult.OK) {
            LOGGER.warn("nsid {} start match rejected: {}", nsid, result);
            sendAskRet(gateCtx, nsid, 8284, 2);
            return;
        }
        LOGGER.info("Player nsid {} started matching", nsid);
        // 与 C++ 一致：成功路径不下发 AskRet
    }

    /**
     * 处理停止匹配请求（改为调用 CCSMatchMgr::TeamStopMatch）。
     */
    public void handleStopMatch(int nsid, GCToCS.AskStopMatch msg, ChannelHandlerContext gateCtx) {
        CsMatchPlayer player = matchPlayers.get(nsid);
        if (player == null || player.getMatchTeamId() == 0) {
            LOGGER.warn("Player nsid {} not in match team, cannot stop match", nsid);
            sendAskRet(gateCtx, nsid, 8285, 1);
            return;
        }
        if (matchMgr != null) {
            matchMgr.teamStopMatch(player);
        }
        LOGGER.info("Player nsid {} stopped matching", nsid);
        // 与 C++ 一致：成功路径不下发 AskRet
    }

    /**
     * 处理请求匹配队伍列表（移植 C++ CCSBattleMgr::OnMsgFromGC_QuestMatchTeamList）。
     *
     * C++ 语义是把玩家推入在线匹配池（PushDataOnlinePlayer），失败回 AskRet；成功路径不下发 AskRet，
     * 队伍信息由 222/223（NotifyMatchTeamBaseInfo / NotifyMatchTeamPlayerInfo）下发。
     */
    public void handleRequestMatchTeamList(int nsid, GCToCS.RequestMatchTeamList msg, ChannelHandlerContext gateCtx) {
        CsMatchPlayer player = matchPlayers.get(nsid);
        if (player == null || player.getMatchTeamId() == 0) {
            LOGGER.warn("Player nsid {} not in match team, reject request match team list", nsid);
            sendAskRet(gateCtx, nsid, 8287, 1);
            return;
        }
        if (matchMgr == null) {
            LOGGER.error("MatchMgr unavailable, cannot push online player for nsid {}", nsid);
            sendAskRet(gateCtx, nsid, 8287, 3);
            return;
        }
        if (!matchMgr.pushDataOnlinePlayer(player)) {
            LOGGER.warn("nsid {} pushDataOnlinePlayer failed", nsid);
            sendAskRet(gateCtx, nsid, 8287, 2);
            return;
        }
        nsidToGateCtx.put(nsid, gateCtx);
        LOGGER.info("Player nsid {} pushed to online match list", nsid);
    }

    /** 取（或按需创建）匹配玩家；重连时仅更新下发通道，保留 teamId 等匹配态 */
    private CsMatchPlayer getOrCreateMatchPlayer(int nsid, Long userId, User user, ChannelHandlerContext gateCtx) {
        int level = Math.max(1, user.getLevel() != null ? user.getLevel() : 1);
        int headId = user.getHeadId() != null ? user.getHeadId() : 0;
        String name = resolvePlayerDisplayName(user, nsid);
        CsMatchPlayer player = matchPlayers.get(nsid);
        if (player == null) {
            player = new CsMatchPlayer(userId, name, headId, level, nsid, gateCtx, user);
            matchPlayers.put(nsid, player);
        } else {
            player.updateGateCtx(gateCtx);
        }
        return player;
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
            LOGGER.error("Failed to send AskRet", e);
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
            LOGGER.info("Sent BattleBaseInfo to nsid {}, battleId={}, mapId={}", nsid, battleId, mapId);
        } catch (Exception e) {
            LOGGER.error("Failed to send BattleBaseInfo", e);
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
        LOGGER.info("Player {} (level {}) joined matchmaking queue", playerName, level);
    }

    /**
     * 从匹配队列移除玩家
     */
    public void removePlayerFromQueue(long playerId) {
        PlayerQueueInfo playerInfo = waitingPlayers.remove(playerId);
        if (playerInfo != null) {
            LOGGER.info("Player {} left matchmaking queue", playerInfo.getPlayerName());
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
        LOGGER.info("Start matching: playerId={}, matchId={}", playerId, matchId);
        return matchId;
    }

    /**
     * 取消匹配
     */
    public boolean cancelMatchmaking(long playerId) {
        PlayerQueueInfo playerInfo = waitingPlayers.remove(playerId);
        if (playerInfo != null) {
            LOGGER.info("Player {} canceled matchmaking", playerInfo.getPlayerName());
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

        // Getter 方法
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

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private SceneServerRegistry sceneServerRegistry;

    @org.springframework.beans.factory.annotation.Autowired
    private com.gzc.just.play.last.war.centralserver.hero.HeroOwnershipService heroOwnershipService;

    // 避免 all-in-one 启动初期重复刷屏
    /** 场景未就绪日志节流时间戳：匹配调度线程与消息线程均可能读写，保留 volatile。 */
    private volatile long lastSceneNotReadyLogMs = 0L;

    /**
     * 匹配达成回调（移植 C++ CCSBattleMgr::OnBattleMached 的第一段）。
     *
     * 原件行为：先把参战队伍的匹配标记关掉（Switch(false)），再按阵营收集玩家，
     * 连同 AI 补位表一起交给建战流程。
     */
    @Override
    public void onBattleMatched(EBattleMatchType matchType, int mapId,
        Map<Integer, List<MatchTeam>> teamList, Map<Integer, Integer> aiRobots) {
        List<PlayerQueueInfo> players = new ArrayList<>();
        if (teamList != null) {
            for (Map.Entry<Integer, List<MatchTeam>> entry : teamList.entrySet()) {
                int camp = entry.getKey();
                if (entry.getValue() == null) {
                    continue;
                }
                for (MatchTeam team : entry.getValue()) {
                    // 与 C++ 一致：达成后关闭匹配标记
                    team.switchMatch(false);
                    for (MatchPlayer member : team.getPlayers()) {
                        if (!(member instanceof CsMatchPlayer)) {
                            continue;
                        }
                        CsMatchPlayer csPlayer = (CsMatchPlayer) member;
                        PlayerQueueInfo info = new PlayerQueueInfo();
                        info.setPlayerId(csPlayer.getUserId());
                        info.setNsid(csPlayer.getNsid());
                        info.setPlayerName(csPlayer.getNickname());
                        info.setLevel(csPlayer.getLevel());
                        info.setMapId(mapId);
                        info.setGateCtx(csPlayer.getGateCtx());
                        info.setGrpId(camp);
                        info.setHeadId(csPlayer.getHeadId());
                        info.setGold(resolvePlayerGold(csPlayer.getUserId()));
                        info.setQueueTime(System.currentTimeMillis());
                        players.add(info);
                    }
                }
            }
        }
        LOGGER.info("OnBattleMached: type={} mapId={} players={} aiRobots={}",
            matchType, mapId, players.size(), aiRobots == null ? 0 : aiRobots.size());

        createBattle(players, mapId, aiRobots);
    }

    /**
     * 创建战斗
     */
    private boolean createBattle(List<PlayerQueueInfo> players, int mapId) {
        return createBattle(players, mapId, java.util.Collections.emptyMap());
    }

    private boolean createBattle(List<PlayerQueueInfo> players, int mapId, Map<Integer, Integer> aiRobots) {
        // 移植说明：C++ CCSBattleMgr::OnBattleMached（CSBattleMgr_AskHandler.cpp:30-48）只判断
        // SceneServer 是否可用，没有「真人数量」门槛——AI 补位（aiRobots）同样是参战单位。
        // 这里曾以 players.size() < 2 拦下建战，导致单人 + AI 的场景永远进不了战斗。
        var cm = centralServerConnector.getConnectionManager();
        if (!cm.hasServerConfig(
            com.gzc.just.play.last.war.common.connection.ServerConnectionManager.ServerType.SCENE_SERVER)) {
            long now = System.currentTimeMillis();
            if (now - lastSceneNotReadyLogMs > 5000) {
                lastSceneNotReadyLogMs = now;
                LOGGER.warn(
                    "SceneServer not ready (no Nacos tcpReady instance yet), postpone createBattle, mapId={}, players={}",
                    mapId, players.stream().map(PlayerQueueInfo::getNsid).toList());
            }
            return false;
        }

        long battleId = battleIdGenerator.next();

        LOGGER.info("createBattle: battleId={}, mapId={}, players={}",
            battleId, mapId, players.stream().map(PlayerQueueInfo::getNsid).toList());

        // 1. 发送 CreateBattle 到 SceneServer
        boolean sent = sendCreateBattleToScene(battleId, mapId, players, aiRobots);
        if (!sent) {
            return false;
        }

        registerBattleSnapshot(battleId, mapId, players, selectedSceneSsId());
        // 对齐 C++ CCSBattle::m_Type：匹配战在建战入口写入类型，供孤儿清除时做玩家状态回收
        if (battleManager != null) {
            battleManager.setBattleType(battleId, com.gzc.just.play.last.war.centralserver.user.BattleType.Match);
            // 对齐 C++ CCSBattle::Start()（CSBattle.cpp:121-130）：战斗登记进表后把玩家置为异步中。
            // 必须在 registerBattleSnapshot 之后——按 battleId 推进需要战斗已在战斗表里。
            battleManager.markPlayersAsync(battleId);
        }

        // 2. 向所有匹配的玩家发送 BattleBaseInfo 与 BattleSeatPosInfo
        //    移植 C++ CCSBattle::Start()（CSBattle.cpp:91-130）：非房间类型在向 SceneServer
        //    发 CreateBattle 之后，给每个真人玩家补发一份完整座位表（真人 + AI 补位）。
        //    客户端只有在收到 MsgId 9 后才会建立 PlayerManager.LocalAccount，
        //    否则选英雄界面点击英雄时会用 null key 查字典并抛 ArgumentNullException。
        GSToGC.BattleSeatPosInfo seatInfo = buildBattleSeatPosInfo(players, aiRobots);

        for (PlayerQueueInfo player : players) {
            ChannelHandlerContext gateCtx = player.getGateCtx();
            if (gateCtx != null && gateCtx.channel().isActive()) {
                sendBattleBaseInfo(gateCtx, player.getNsid(), battleId, mapId);
                sendBattleSeatPosInfo(gateCtx, player.getNsid(), seatInfo);
            }
        }
        return true;
    }

    /**
     * 组装战斗座位表（GSToGC.BattleSeatPosInfo，MsgId 9）。
     *
     * 移植 C++ CCSBattle::Start()（CSBattle.cpp:91-130）：真人按 seat 1..N 顺序、AI 按 aiRobots 的
     * 座位号，逐条填 pos / guid / nickname / headid / gold，ifmaster=false、ifready=true，AI gold=0。
     * seat 与 guid 必须与 {@link #sendCreateBattleToScene} 下发给 SceneServer 的 CreateBattle 一致，
     * 否则客户端座位显示会与服务端错位。
     */
    GSToGC.BattleSeatPosInfo buildBattleSeatPosInfo(List<PlayerQueueInfo> players, Map<Integer, Integer> aiRobots) {
        GSToGC.BattleSeatPosInfo.Builder seatMsg = GSToGC.BattleSeatPosInfo.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleSeatPosInfo);

        int seat = 0;
        if (players != null) {
            for (PlayerQueueInfo player : players) {
                if (player == null) {
                    continue;
                }
                seat++;
                seatMsg.addPosinfo(GSToGC.BattleSeatPosInfo.PosInfo.newBuilder()
                    .setPos(seat)
                    .setGuid(player.getPlayerId())
                    .setNickname(player.getPlayerName() == null ? "" : player.getPlayerName())
                    .setIfmaster(false)
                    .setIfready(true)
                    .setHeadid(player.getHeadId())
                    .setGold(player.getGold()));
            }
        }
        if (aiRobots != null) {
            for (Map.Entry<Integer, Integer> ai : aiRobots.entrySet()) {
                // 与 sendCreateBattleToScene 保持一致：AI 的 guid = 900000000 + 座位号
                seatMsg.addPosinfo(GSToGC.BattleSeatPosInfo.PosInfo.newBuilder()
                    .setPos(ai.getKey())
                    .setGuid(AI_ROBOT_GUID_BASE + ai.getKey())
                    .setNickname(AI_ROBOT_NAME_PREFIX + ai.getKey())
                    .setIfmaster(false)
                    .setIfready(true)
                    .setHeadid(0)
                    .setGold(0));
            }
        }
        return seatMsg.build();
    }

    /**
     * 下发战斗座位表给客户端（经 Gate 转发的 CSToGS.OrderPostToGC，othermsgid=9）。
     */
    private void sendBattleSeatPosInfo(ChannelHandlerContext gateCtx, int nsid, GSToGC.BattleSeatPosInfo seatInfo) {
        try {
            CSToGS.OrderPostToGC.UserNetInfo userNetInfo = CSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                .setGcnid(nsid)
                .build();

            CSToGS.OrderPostToGC order = CSToGS.OrderPostToGC.newBuilder()
                .setMsgid(CSToGS.MsgID.eMsgToGSFromCS_OrderPostToGC)
                .addUsernetinfo(userNetInfo)
                .setOthermsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleSeatPosInfo_VALUE)
                .setOthermsg(seatInfo.toByteString())
                .build();

            NetUtils.sendMsg(gateCtx.channel(), 24581, order);
            LOGGER.info("Sent BattleSeatPosInfo to nsid {}, seats={}", nsid, seatInfo.getPosinfoCount());
        } catch (Exception e) {
            LOGGER.error("Failed to send BattleSeatPosInfo", e);
        }
    }

    /** 取玩家金币（对应 C++ CCSUser::GetGold()）；查不到用户时为 0，不阻断建战。 */
    private long resolvePlayerGold(long userId) {
        if (userStatusService == null || userId <= 0) {
            return 0L;
        }
        User user = userStatusService.getUserInfoObject(userId);
        return user != null && user.getGold() != null ? user.getGold() : 0L;
    }

    private boolean sendCreateBattleToScene(long battleId, int mapId, List<PlayerQueueInfo> players,
        Map<Integer, Integer> aiRobots) {
        try {
            CSToSS.CreateBattle.Builder builder = CSToSS.CreateBattle.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_CreateBattle)
                .setBattleid(battleId)
                .setMapid(mapId)
                .setBattletype(CSToSS.CreateBattle.BattleType.eBattleType_Match);

            int seat = 0;
            for (PlayerQueueInfo player : players) {
                seat++;
                CSToSS.CreateBattle.CreateBattleUserInfo.Builder userBuilder =
                    CSToSS.CreateBattle.CreateBattleUserInfo.newBuilder();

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
                userBuilder
                    .setGrpID(player.getGrpId() > 0 ? player.getGrpId() : resolveGroupIdBySeat(seat, players.size()));

                // 移植 C++ CCSBattle::AddBattleHeroAndOtherList：真人条目携带可选英雄，
                // SceneServer 的 IfCanSelectHero 只认这个列表，没有本地兜底。
                if (heroOwnershipService != null) {
                    for (int heroId : heroOwnershipService.ownedHeroIds(player.getPlayerId())) {
                        userBuilder.addCanUseHeroList(heroId);
                    }
                }

                builder.addUserinfo(userBuilder);
            }
            // AI 补位（aiRobots: key=座位号, value=阵营）
            if (aiRobots != null) {
                for (Map.Entry<Integer, Integer> ai : aiRobots.entrySet()) {
                    CSToSS.SUserNetInfo aiNet = CSToSS.SUserNetInfo.newBuilder()
                        .setN32GSID(defaultGateServerId)
                        .setN32GCNSID(0)
                        .build();
                    CSToSS.CreateBattle.CreateBattleUserInfo.Builder aiUser =
                        CSToSS.CreateBattle.CreateBattleUserInfo.newBuilder()
                            .setUsernetinfo(aiNet)
                            .setGuid(AI_ROBOT_GUID_BASE + ai.getKey())
                            .setSeat(ai.getKey())
                            .setGrpID(ai.getValue())
                            .setNickName(AI_ROBOT_NAME_PREFIX + ai.getKey())
                            .setVipLv(0)
                            .setIfAiRobot(true);
                    builder.addUserinfo(aiUser);
                }
            }

            // 对齐 C++ CCSBattle::Start()（CSBattle.cpp:121-130）：**下发之前**先把玩家置为异步中。
            // 这里必须传玩家列表——此时战斗尚未登记进 battleMap，按 battleId 推不动。
            if (battleManager != null) {
                battleManager.markPlayersAsync(battleId,
                    players.stream().map(PlayerQueueInfo::getPlayerId).toList());
            }

            // 对齐 C++ CCSKernel::GetMiniBattleNumSS()：先选定承载实例，再把建战请求只发给它。
            // 注册表尚未登记任何实例时（部署未走注册流程）退回按服务类型发送，避免建战直接失败。
            boolean registryReady = sceneServerRegistry != null && sceneServerRegistry.hasInstances();
            Integer targetSsid = null;
            Channel targetChannel = null;
            if (registryReady) {
                targetSsid = sceneServerRegistry.selectLeastLoadedSsid();
                targetChannel = sceneServerRegistry.findChannel(targetSsid);
            if (targetChannel == null) {
                LOGGER.warn("Send CreateBattle failed: no usable SceneServer instance, battleId={}", battleId);
                rollbackPlayersToLobby(battleId);
                return false;
            }
            }
            if (targetChannel == null) {
                boolean legacyOk = centralServerConnector.getConnectionManager().trySendMsg(
                    com.gzc.just.play.last.war.common.connection.ServerConnectionManager.ServerType.SCENE_SERVER,
                    CSToSS.MsgId.eMsgToSSFromCS_CreateBattle_VALUE,
                    builder.build());
                if (legacyOk) {
                    LOGGER.info("Sent CreateBattle to SceneServer (no instance registry yet): battleId={}", battleId);
                } else {
                    LOGGER.warn("Send CreateBattle to SceneServer failed (scene not connected yet): battleId={}",
                        battleId);
                    rollbackPlayersToLobby(battleId);
                }
                return legacyOk;
            }

            boolean ok;
            try {
                // 目标连接来自 acceptor（SceneServer 注册时登记的那条），pipeline 只有 addNettyCodec，
                // 没有 ServerToServerMessageEncoder，SHALL 走写 ByteBuf 的 sendMsg，否则消息被静默丢弃。
                NetUtils.sendMsg(targetChannel, CSToSS.MsgId.eMsgToSSFromCS_CreateBattle_VALUE,
                    builder.build());
                ok = true;
            } catch (Exception e) {
                LOGGER.error("Send CreateBattle to SceneServer failed: battleId={}, ssId={}", battleId, targetSsid, e);
                ok = false;
            }

            if (!ok) {
                rollbackPlayersToLobby(battleId);
            }

            if (ok) {
                if (sceneServerRegistry != null) {
                    sceneServerRegistry.addBattleNum(targetSsid, 1);
                }
                LOGGER.info("Sent CreateBattle to SceneServer: battleId={}, ssId={}", battleId, targetSsid);
            }

            return ok;

        } catch (Exception e) {
            LOGGER.error("Failed to send CreateBattle to SceneServer", e);
            return false;
        }
    }

    /**
     * 建战下发失败时把玩家回滚到「匹配 / 等待」，避免卡在异步中。
     *
     * @param battleId 战斗 ID
     */
    private void rollbackPlayersToLobby(long battleId) {
        if (battleManager != null) {
            battleManager.rollbackPlayersToLobby(battleId);
        }
    }

    /**
     * 选定承载本次建战的 SceneServer 实例（对齐 C++ CCSKernel::GetMiniBattleNumSS()）。
     *
     * @return 选中的 ssid；无可用实例时返回 null
     */
    private Integer selectedSceneSsId() {
        if (sceneServerRegistry != null) {
            Integer selected = sceneServerRegistry.selectLeastLoadedSsid();
            if (selected != null) {
                return selected;
            }
        }
        // 注册表不可用时退回「当前连接上的 SS 身份」，保证单实例部署行为不变
        if (centralServerConnector == null || centralServerConnector.getConnectionManager() == null) {
            return null;
        }
        return SceneServerIdentity.readSsid(centralServerConnector.getConnectionManager()
            .getConnection(com.gzc.just.play.last.war.common.connection.ServerConnectionManager.ServerType.SCENE_SERVER));
    }

    private void registerBattleSnapshot(long battleId, int mapId, List<PlayerQueueInfo> players, Integer ssId) {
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
            playerGroupIds,
            ssId);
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

        private int grpId;

        private int headId;   // 对应 C++ CCSUser::GetHeadID()

        private long gold;    // 对应 C++ CCSUser::GetGold()

        private int mapId;

        private long queueTime;

        private boolean matching;

        private ChannelHandlerContext gateCtx;

        // Getter 与 Setter
        public long getPlayerId() {
            return playerId;
        }

        public void setPlayerId(long playerId) {
            this.playerId = playerId;
        }

        public int getNsid() {
            return nsid;
        }

        public void setNsid(int nsid) {
            this.nsid = nsid;
        }

        public String getPlayerName() {
            return playerName;
        }

        public void setPlayerName(String playerName) {
            this.playerName = playerName;
        }

        public int getLevel() {
            return level;
        }

        public void setLevel(int level) {
            this.level = level;
        }

        public int getMatchType() {
            return matchType;
        }

        public int getGrpId() {
            return grpId;
        }

        public void setGrpId(int grpId) {
            this.grpId = grpId;
        }

        public int getHeadId() {
            return headId;
        }

        public void setHeadId(int headId) {
            this.headId = headId;
        }

        public long getGold() {
            return gold;
        }

        public void setGold(long gold) {
            this.gold = gold;
        }

        public void setMatchType(int matchType) {
            this.matchType = matchType;
        }

        public int getMapId() {
            return mapId;
        }

        public void setMapId(int mapId) {
            this.mapId = mapId;
        }

        public long getQueueTime() {
            return queueTime;
        }

        public void setQueueTime(long queueTime) {
            this.queueTime = queueTime;
        }

        public boolean isMatching() {
            return matching;
        }

        public void setMatching(boolean matching) {
            this.matching = matching;
        }

        public ChannelHandlerContext getGateCtx() {
            return gateCtx;
        }

        public void setGateCtx(ChannelHandlerContext gateCtx) {
            this.gateCtx = gateCtx;
        }

        public int getLevelGroup() {
            // 每10级为一个组
            return (level / 10) * 10;
        }
    }
}
