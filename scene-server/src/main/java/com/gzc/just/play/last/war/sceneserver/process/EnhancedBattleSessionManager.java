package com.gzc.just.play.last.war.sceneserver.process;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import javax.inject.Inject;

import com.google.protobuf.Message;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleRuntime;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessionBroadcastOutbound;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessionRuntimeFactory;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessionUnicastOutbound;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleUnregisterTask;
import com.gzc.just.play.last.war.sceneserver.battle.manager.FinishBattleCommand;
import com.gzc.just.play.last.war.sceneserver.battle.manager.UserNetSnapshot;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoAccess;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoAccess;
import com.gzc.just.play.last.war.sceneserver.battle.system.UserNetInfoService;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleInfoQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleUserInfoQueryDao;

/**
 * 增强的战斗会话管理器
 * 使用虚拟线程为每个战斗创建独立的BattleSession
 * 对应C++的SSBattleMgr
 */
public class EnhancedBattleSessionManager
    implements
        ProcessService,
        InboundMessageRouteSink,
        BattleMappingsClearSink,
        UserNetInfoOwnerSink,
        BattleOutboundOwnerSink,
        UserNetSnapshotLookup,
        BattleBroadcastAccess {

    /** 战斗中用户信息别名与兜底写入能力，由编译期图注入。 */
    private final BattleUserInfoAccess battleUserInfoAccess;

    /** 战斗信息状态与派生计算能力，由编译期图注入。 */
    private final BattleInfoAccess battleInfoAccess;

    private static final Logger LOGGER = LoggerFactory.getLogger(EnhancedBattleSessionManager.class);

    private GateServerManager gateServerManager;

    /** 进程全局 actor：承接销毁回调等跨战斗命令投递（由图入口显式接线）。 */
    private GlobalActorCommandSink globalActor;

    private final ProcessBattleInfoQueryDao processBattleInfoQueryDao;

    private final ProcessBattleUserInfoQueryDao processBattleUserInfoQueryDao;

    private final BattleSessionRegistry sessionRegistry;

    private final BattleSessionRuntimeFactory runtimeFactory;

    private final UserNetRegistry userNetRegistry;

    /** 用户网络信息有效性判定服务，由编译期图注入。 */
    private final UserNetInfoService userNetInfoService;

    // ==================== 心跳相关 ====================

    /** 由编译期子图经 {@code @BindsInstance} 绑定的运行期依赖构造注入。 */
    @Inject
    public EnhancedBattleSessionManager(BattleSessionRegistry sessionRegistry,
        BattleSessionRuntimeFactory runtimeFactory,
        UserNetRegistry userNetRegistry,
        GateServerManager gateServerManager,
        ProcessBattleUserInfoQueryDao processBattleUserInfoQueryDao,
        ProcessBattleInfoQueryDao processBattleInfoQueryDao,
        UserNetInfoService userNetInfoService, BattleInfoAccess battleInfoAccess,
        BattleUserInfoAccess battleUserInfoAccess) {
        this.battleUserInfoAccess = battleUserInfoAccess;

        this.battleInfoAccess = battleInfoAccess;

        this.userNetInfoService = userNetInfoService;
        this.sessionRegistry = sessionRegistry;
        this.runtimeFactory = runtimeFactory;
        this.userNetRegistry = userNetRegistry;
        this.gateServerManager = gateServerManager;
        this.processBattleUserInfoQueryDao = processBattleUserInfoQueryDao;
        this.processBattleInfoQueryDao = processBattleInfoQueryDao;
    }

    /**
     * 注入由图构造的进程全局 actor。
     *
     * <p>由 {@code ProcessGraphEntry} 在显式建图后调用，替代 Spring 字段注入；
     * 未接线时 {@code submitBattleUnregister} 退回就地清理（仅测试 / 异常路径）。
     *
     * @param globalActor 由图持有的进程全局 actor
     */
    public void setGlobalActor(GlobalActorCommandSink globalActor) {
        this.globalActor = globalActor;
    }

    /**
     * 投递全局命令：进程级状态唯一的跨线程写入口。
     *
     * <p>SHALL NOT 提供 owner 线程内联执行分支；同线程调用直接调业务方法。
     *
     * @param command 待执行命令
     * @return 是否投递成功
     */
    public boolean submitGlobalCommand(ProcessGlobalCommand command) {
        if (globalActor == null) {
            LOGGER.warn("Global actor not wired, command rejected: command={}", command.getClass().getSimpleName());
            return false;
        }
        // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：连接线程 / 生命周期管理线程 → 进程全局 actor
        boolean accepted = globalActor.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, command);
        if (!accepted) {
            LOGGER.error("Global actor rejected command: command={}", command.getClass().getSimpleName());
        }
        return accepted;
    }

    /**
     * 使用指定战斗ID创建战斗会话（用于CS下发的CreateBattle）
     */
    public BattleInfo createBattleWithId(long battleId,
        SceneBattleType battleType,
        Integer mapId,
        Integer maxPlayers) {

        BattleInfo existingBattle = sessionRegistry.getBattleInfo(battleId);
        BattleSession existingSession = sessionRegistry.getBattleSession(battleId);
        if (existingBattle != null && existingSession != null) {
            // 对齐 C++ CSSBattleMgr::OnMsgFromCS_CreateBattle（SSBattleMgr_CSMsg.cpp:37-41）：
            // battleId 已存在时记 warning 并返回 eEc_existBattle，既不重装配也不重建。
            LOGGER.warn("CreateBattle rejected, battle already exists: battleId={}, mapId={}, requestedType={}",
                battleId,
                mapId,
                battleType);
            return existingBattle;
        }
        if (existingBattle != null || existingSession != null) {
            LOGGER.warn("CreateBattle found inconsistent residue, rebuilding: battleId={}, hasBattle={}, hasSession={}",
                battleId,
                existingBattle != null,
                existingSession != null);
            sessionRegistry.unregisterBattle(battleId);
        }

        BattleRuntime runtime = runtimeFactory.createRuntime(
            battleId,
            battleType,
            mapId,
            maxPlayers,
            new BattleSessionBroadcastOutbound(this),
            new BattleSessionUnicastOutbound(this));

        BattleInfo battle = runtime.getBattleInfo();
        BattleSession battleSession = runtime.getBattleSession();
        sessionRegistry.registerBattle(battleId, battle, battleSession);

        LOGGER.info("Created new battle session (pending start): battleId={}, type={}, mapId={}, seed={}",
            battleId, battleType, mapId, battleSession.getRandomSeed());

        return battle;
    }

    /**
     * 启动已装配完成的战斗 owner 线程。
     *
     * <p>SHALL 在建战初始化（状态 / deadline / 玩家）全部写入之后调用，
     * 靠 {@code Thread.start()} 的发布边把这些写入发布给 owner 线程。
     *
     * @param battleId 战斗 ID
     */
    public void startBattle(long battleId) {
        BattleSession session = sessionRegistry.getBattleSession(battleId);
        if (session == null) {
            LOGGER.warn("Cannot start battle, session missing: battleId={}", battleId);
            return;
        }
        session.start();
        LOGGER.info("Started battle owner thread: battleId={}", battleId);
    }

    /**
     * 获取战斗会话
     */
    public BattleSession getBattleSession(Long battleId) {
        return sessionRegistry.getBattleSession(battleId);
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
            LOGGER.warn("Battle or session does not exist: battleId={}", battleId);
            return false;
        }

        if (battleInfoAccess.isFull(battle)) {
            LOGGER.warn("Battle is full: battleId={}", battleId);
            return false;
        }

        // 添加到BattleInfo
        battleInfoAccess.addBattleUser(battle, userInfo);
        sessionRegistry.bindUserToBattle(processBattleUserInfoQueryDao.queryUserId(userInfo), battleId);

        // 添加到BattleSession
        session.addPlayer(processBattleUserInfoQueryDao.queryUserId(userInfo),
            processBattleUserInfoQueryDao.queryNickname(userInfo));
        session.getCapabilityBundle().setPlayerIsAi(processBattleUserInfoQueryDao.queryUserId(userInfo),
            Boolean.TRUE.equals(battleUserInfoAccess.getIsAI(userInfo)));

        // 装配期 owner 线程尚未启动，靠 Thread.start() 发布边统一可见；日志取值 SHALL 容忍 null。
        Thread ownerThread = session.getProcessingThread();
        LOGGER.info("Player joined battle session: userId={}, battleId={}, playerCount={}, thread={}",
            processBattleUserInfoQueryDao.queryUserId(userInfo), battleId, battleInfoAccess.getPlayerCount(battle),
            ownerThread != null ? ownerThread.getName() : "pending-start");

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
            processBattleInfoQueryDao.queryPlayerInfos(battle).remove(userId);
        }

        if (session != null) {
            session.removePlayer(userId);
        }

        // 检查是否需要结束战斗
        if (battle != null && processBattleInfoQueryDao.queryPlayerInfos(battle).isEmpty()) {
            endBattle(battleId);
        }

        LOGGER.info("Player left battle session: userId={}, battleId={}, playerCount={}",
            userId, battleId, battle != null ? battleInfoAccess.getPlayerCount(battle) : 0);
    }

    /**
     * 获取用户的战斗会话
     */
    public BattleSession getUserBattleSession(Long userId) {
        return sessionRegistry.getUserBattleSession(userId);
    }

    /**
     * 获取用户的战斗信息
     */
    public BattleInfo getUserBattleInfo(Long userId) {
        return sessionRegistry.getUserBattleInfo(userId);
    }

    /** 更新 guid -> (gsid,gcnid) 映射，并维护反向 netinfo -> guid 索引。 */
    public void updateUserNetInfo(long guid, int gateServerId, int gameClientNetId) {
        if (guid <= 0 || gateServerId <= 0 || gameClientNetId <= 0) {
            LOGGER.warn("updateUserNetInfo ignored invalid args: guid={}, gateServerId={}, gameClientNetId={}", guid,
                gateServerId, gameClientNetId);
            return;
        }
        userNetRegistry.updateUserNetInfo(guid, gateServerId, gameClientNetId);
    }

    /** 清理 guid 的网络信息（对齐 C++ OnOffline/ClearNetInfo 语义）。 */
    public void clearUserNetInfo(long guid) {
        if (guid <= 0) {
            return;
        }
        userNetRegistry.clearUserNetInfo(guid);
    }

    public UserNetSnapshot queryUserNetSnapshot(long guid) {
        return userNetRegistry.queryUserNetSnapshot(guid);
    }

    public Integer getUserGateServerId(long guid) {
        return userNetRegistry.getUserGateServerId(guid);
    }

    public Integer getUserGcNetId(long guid) {
        return userNetRegistry.getUserGcNetId(guid);
    }

    /** 通过 (gsid,gcnid) 反查 guid：用于把 Gate 转发的 nsid 路由回稳定 guid。 */
    public Long resolveGuidByNetInfo(int gateServerId, int gameClientNetId) {
        if (gateServerId <= 0 || gameClientNetId <= 0) {
            return null;
        }
        return userNetRegistry.resolveGuidByNetInfo(gateServerId, gameClientNetId);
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

        UserNetSnapshot netInfo = queryUserNetSnapshot(guid);
        if (!userNetInfoService.isValidSnapshot(netInfo)) {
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
        if (battle == null || processBattleInfoQueryDao.queryPlayerInfos(battle) == null
            || processBattleInfoQueryDao.queryPlayerInfos(battle).isEmpty()) {
            return;
        }

        String msgStr = new String(msg.toByteArray(), StandardCharsets.ISO_8859_1);

        Map<Integer, List<SSToGS.OrderPostToGC.UserNetInfo>> byGsid = new HashMap<>();
        int missingNetInfo = 0;

        for (BattleUserInfo u : processBattleInfoQueryDao.queryPlayerInfos(battle).values()) {
            if (u == null) {
                continue;
            }
            long guid = processBattleUserInfoQueryDao.queryUserId(u);
            UserNetSnapshot netInfo = queryUserNetSnapshot(guid);
            if (!userNetInfoService.isValidSnapshot(netInfo)) {
                missingNetInfo++;
                continue;
            }

            int gsid = netInfo.getGateServerId();
            int gcnid = netInfo.getGameClientNetId();

            var infos = byGsid.get(gsid);
            if (infos == null) {
                infos = new ArrayList<>();
                byGsid.put(gsid, infos);
            }
            infos.add(
                SSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                    .setGsid(gsid)
                    .setGcnid(gcnid)
                    .build());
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

        if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectRunState_VALUE
            || otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState_VALUE) {
            LOGGER.debug(
                "[BATTLE_MOVE_SYNC] broadcastToBattle: battleId={}, otherMsgId={}, usersTotal={}, gsTargets={}, gsUsers={},missingNetInfo={}",
                battleId, otherMsgId, processBattleInfoQueryDao.queryPlayerInfos(battle).size(), sentGsCount,
                sentGsUsers,
                missingNetInfo);
        }
    }

    /**
     * 结束战斗：终态与战斗内状态写 SHALL 落在 owner 线程，注册表清理 SHALL 投递给全局线程。
     */
    public void endBattle(Long battleId) {
        BattleInfo battle = getBattleInfo(battleId);
        BattleSession session = getBattleSession(battleId);

        if (battle == null && session == null) {
            return;
        }
        if (session != null) {
            // @ThreadDispatch(ThreadDispatchRoute.PROCESS_TO_BATTLE)：连接线程 / 生命周期管理线程 → 每战斗 actor 线程
            session.offerCommand(ThreadDispatchRoute.PROCESS_TO_BATTLE, new FinishBattleCommand(this, battleId));
        } else {
            LOGGER.warn("End battle without session, only unregister: battleId={}", battleId);
            submitBattleUnregister(battleId);
        }
    }

    /** 终态写入与会话停止 SHALL 只在 owner 线程内执行。 */
    public void finishBattleInOwnerThread(Long battleId) {
        BattleInfo battle = getBattleInfo(battleId);
        BattleSession session = getBattleSession(battleId);

        // 更新BattleInfo状态
        if (battle != null) {
            battleInfoAccess.setStatus(battle, BattleState.FINISHED);
            processBattleInfoQueryDao.updateEndTime(battle, System.currentTimeMillis());
            battleInfoAccess.setDuration(battle,
                processBattleInfoQueryDao.queryEndTime(battle) - processBattleInfoQueryDao.queryStartTime(battle));

            // 移除所有玩家
            List<Long> playerIds = new ArrayList<>();
            for (BattleUserInfo user : processBattleInfoQueryDao.queryPlayerInfos(battle).values()) {
                playerIds.add(processBattleUserInfoQueryDao.queryUserId(user));
            }
            for (Long playerId : playerIds) {
                removePlayerFromBattle(playerId);
            }
        }

        // 更新BattleSession状态（对齐 C++ CSSBattle::SetBattleState）
        if (session != null) {
            session.setBattleState(BattleState.FINISHED);
        }

        // 停止BattleSession
        if (session != null) {
            session.stop();
        }

        submitBattleUnregister(battleId);

        LOGGER.info("Battle ended: battleId={}, duration={}ms",
            battleId, battle != null ? battleInfoAccess.getDuration(battle) : 0);
    }

    /** 注册表清理 SHALL 由进程全局线程执行，SHALL NOT 由非 owner 线程就地写。 */
    private void submitBattleUnregister(Long battleId) {
        submitGlobalCommand(new BattleUnregisterTask(sessionRegistry, battleId));
    }

    /**
     * 提交战斗消息到对应的战斗会话（可携带 Netty ctx）：只做命令投递。
     */
    public boolean submitBattleMessage(Long battleId, Long userId, Integer messageId, byte[] messageBytes,
        ChannelHandlerContext ctx) {
        if (battleId == null || battleId <= 0) {
            LOGGER.warn("submitBattleMessage invalid battleId: battleId={}, userId={}, msgId={}", battleId, userId,
                messageId);
            return false;
        }
        if (messageId == null || messageId <= 0) {
            LOGGER.warn("submitBattleMessage invalid messageId: battleId={}, userId={}, msgId={}", battleId, userId,
                messageId);
            return false;
        }
        return submitGlobalCommand(new RouteInboundBattleMessageCommand(
            this, battleId, userId, messageId, messageBytes, ctx, false));
    }

    public boolean submitBattleMessage(Long battleId, Long userId, Integer messageId, byte[] messageBytes) {
        return submitBattleMessage(battleId, userId, messageId, messageBytes, null);
    }

    /** 在进程全局 actor 线程内执行入站消息路由。 */
    public boolean routeInboundMessageInOwnerThread(Long battleId, Long userId, Integer messageId,
        byte[] messageBytes, ChannelHandlerContext ctx) {
        // EnterBattle 是建立 user<->battle 映射的关键入口：不能依赖 userToBattle 预先存在。

        // 否则会出现：CreateBattle 未及时到达/映射未建立 -> EnterBattle 被拦截 -> 永远无法 joinBattle -> TrySelectHero 永远超时。
        boolean isEnterBattle =
            (messageId != null && messageId == GCToSS.MsgNum.eMsgToGSToSSFromGC_AskEnterBattle_VALUE);

        BattleSession session = getBattleSession(battleId);
        if (session == null) {
            // 对齐 C++ CSSBattleMgr::OnMsgFromGC_AskEnterBattle（SSBattleMgr_GCMsg.cpp:51-57）：
            // 战斗不存在时返回 eEC_InvalidBattleID，不就地创建占位战斗。
            LOGGER.warn("Battle session does not exist, reject msg: battleId={}, userId={}, msgId={}", battleId, userId,
                messageId);
            logInboundReject(battleId, userId, messageId);
            return false;
        }

        // 除 EnterBattle 外的消息必须验证用户已在 battle 中
        if (!isEnterBattle) {
            Long trackedBattleId = sessionRegistry.getBattleIdByUser(userId);
            if (!Objects.equals(trackedBattleId, battleId)) {
                LOGGER.warn("User {} is not in battle {} (msgId={})", userId, battleId, messageId);
                logInboundReject(battleId, userId, messageId);
                return false;
            }
        }

        // 不再在“收包点”缓存 user->channel；路由必须依赖 guid->(gsid,gcnid) 映射（对齐 C++）。
        boolean submitted = session.getCapabilityBundle().submitMessage(userId, messageId, messageBytes, ctx);
        if (!submitted) {
            logInboundReject(battleId, userId, messageId);
        }
        return submitted;
    }

    /** 在 owner 线程内记录入站投递失败的诊断信息，含真实战斗总数。 */
    private void logInboundReject(Long battleId, Long userId, Integer messageId) {
        LOGGER.warn("[BATTLE_FLOW] Inbound submit failed: battleId={}, userId={}, msgId={}, battlesTotal={}",
            battleId, userId, messageId, getTotalBattleCount());
    }

    /**
     * 根据用户ID自动路由到其所在战斗：只做命令投递。
     */
    public boolean submitPlayerMessageByUser(Long userId, Integer messageId, byte[] messageBytes,
        ChannelHandlerContext ctx) {
        return submitGlobalCommand(new RouteInboundBattleMessageCommand(
            this, null, userId, messageId, messageBytes, ctx, true));
    }

    /** 在进程全局 actor 线程内按用户反查战斗后路由。 */
    public boolean routePlayerMessageInOwnerThread(Long userId, Integer messageId, byte[] messageBytes,
        ChannelHandlerContext ctx) {
        Long battleId = sessionRegistry.getBattleIdByUser(userId);
        if (battleId == null) {
            LOGGER.warn("User {} is not in any battle", userId);
            logInboundReject(null, userId, messageId);
            return false;
        }
        return routeInboundMessageInOwnerThread(battleId, userId, messageId, messageBytes, ctx);
    }

    /**
     * 获取活跃战斗数量
     */
    public int getActiveBattleCount() {
        return sessionRegistry.getActiveBattleCount();
    }

    public List<BattleInfo> getAllBattleInfos() {
        return sessionRegistry.getAllBattleInfos();
    }

    /**
     * 获取总战斗数量
     */
    public int getTotalBattleCount() {
        return sessionRegistry.getTotalBattleCount();
    }

    /**
     * 获取所有活跃战斗列表
     */
    public List<BattleInfo> getActiveBattles() {
        return sessionRegistry.getAllBattleInfos();
    }

    /**
     * 获取玩家的战斗信息
     */
    public BattleUserInfo getPlayerBattleInfo(Long userId) {
        BattleInfo battle = getUserBattleInfo(userId);
        if (battle == null) {
            return null;
        }

        return processBattleInfoQueryDao.queryPlayerInfos(battle).get(userId);
    }

    /**
     * 更新玩家战斗信息
     */
    public void updatePlayerBattleInfo(Long userId, BattleUserInfo userInfo) {
        BattleInfo battle = getUserBattleInfo(userId);
        if (battle != null) {
            processBattleInfoQueryDao.queryPlayerInfos(battle).put(userId, userInfo);
        }
    }

    /**
     * 清除所有战斗数据（仅用于测试或关闭）：只做命令投递。
     */
    public void clearAllBattles() {
        submitGlobalCommand(new ClearBattleMappingsCommand(this));
    }

    /** 在进程全局 actor 线程内停止所有会话并清空注册表。 */
    public void clearAllBattlesInOwnerThread() {
        // 停止所有战斗会话
        for (BattleSession session : sessionRegistry.getBattleSessions()) {
            try {
                session.stop();
            } catch (Exception e) {
                LOGGER.error("Error stopping battle session", e);
            }
        }

        // 清除所有映射
        sessionRegistry.clearBattleMappings();
        userNetRegistry.clear();

        LOGGER.info("Cleared all battle data and sessions");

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

    /** 在进程全局 actor 线程内登记网络索引。 */
    @Override
    public void updateUserNetInfoInOwnerThread(long guid, int gateServerId, int gameClientNetId) {
        updateUserNetInfo(guid, gateServerId, gameClientNetId);
    }

    /** 在进程全局 actor 线程内清理网络索引。 */
    @Override
    public void clearUserNetInfoInOwnerThread(long guid) {
        clearUserNetInfo(guid);
    }

    /** 在进程全局 actor 线程内按 (gsid,nsid) 反查 guid，未登记时记 WARN 并返回 null。 */
    @Override
    public Long resolveGuidByNetInfoInOwnerThread(int gsid, int nsid) {
        Long guid = resolveGuidByNetInfo(gsid, nsid);
        if (guid == null) {
            LOGGER.warn("GSUserOffline cannot resolve guid by netinfo: gsid={}, nsid={}", gsid, nsid);
        }
        return guid;
    }

    /** 在进程全局 actor 线程内读取 guid 的网络索引。 */
    @Override
    public UserNetSnapshot queryUserNetSnapshotInOwnerThread(long guid) {
        return queryUserNetSnapshot(guid);
    }

    /** 在进程全局 actor 线程内按 gsid 取 Gate 连接信息。 */
    @Override
    public com.gzc.just.play.last.war.sceneserver.gs.GateServerInfo getGateServerInOwnerThread(int gsid) {
        return gateServerManager.getGateServer(gsid);
    }

    /** 在进程全局 actor 线程内向 Gate channel 下发回包。 */
    @Override
    public void sendToGateServerInOwnerThread(io.netty.channel.Channel channel, int msgId, byte[] payload) {
        gateServerManager.sendToGateServer(channel, msgId, payload);
    }

}
