package com.gzc.just.play.last.war.robotclient;

import java.util.EnumMap;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import io.netty.bootstrap.Bootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.timeout.IdleStateHandler;
import io.netty.util.AttributeKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.handler.FrameworkServerType;
import com.gzc.just.play.last.war.common.handler.VirtualThreadServerFramework;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.common.scanner.MessageDeserializerScanner;
import com.gzc.just.play.last.war.common.scanner.MessageHandlerScanner;
import com.gzc.just.play.last.war.common.thread.VirtualExecutors;
import com.gzc.just.play.last.war.protobuf.gc.gctobs.GCToBS;
import com.gzc.just.play.last.war.protobuf.gc.gctocs.GCToCS;
import com.gzc.just.play.last.war.protobuf.gc.gctols.GCToLS;
import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.robotclient.statemachine.BattleSubState;
import com.gzc.just.play.last.war.robotclient.statemachine.RobotState;
import com.gzc.just.play.last.war.robotclient.statemachine.RobotStateMachine;

/**
 * 基于Netty的机器人客户端
 * 使用统一的VirtualThreadServerFramework虚拟线程框架处理消息
 */
public class NettyRobotClient {
    private static final Logger LOGGER = LoggerFactory.getLogger(NettyRobotClient.class);

    public static final AttributeKey<NettyRobotClient> CLIENT_KEY = AttributeKey.valueOf("NettyRobotClient");

    private static final int MSG_ID_LS_LOGIN = 40961;

    private static final int MSG_ID_BS_LOGIN = 32770;

    private static final int MSG_ID_GS_LOGIN = 8193;

    private static final int MSG_ID_GS_COMPLETE_INFO = 8195;

    private static final int MSG_ID_GS_CREATE_MATCH_TEAM = 8280;

    private static final int MSG_ID_GS_START_MATCH = 8284;

    private static final int MSG_ID_SS_ENTER_BATTLE = 16386;

    private static final int MSG_ID_SS_TRY_SELECT_HERO = 16505;

    private static final int MSG_ID_SS_SELECT_HERO = 16506;

    private static final int MSG_ID_SS_LOAD_COMPLETE = 16520;

    private static final int MSG_ID_SS_MOVE_POS = 16409;

    private static final int MSG_ID_SS_USE_SKILL = 16395;

    private static final int MSG_ID_SS_HEARTBEAT = GCToSS.MsgNum.eMsgToGSToSSFromGC_AskPingSS_VALUE;

    private static final int DEFAULT_MATCH_MAP = 1002;

    // 机器人状态
    private final RobotClientConfig config;

    private final long robotId;

    private final AtomicBoolean connected = new AtomicBoolean(false);

    /** 连接建立时间：连接线程写、机器人业务线程读，属跨线程发布，保留 volatile。 */
    private volatile long connectionTime = 0;

    // 网络组件
    private final EventLoopGroup workerGroup;

    private final Bootstrap bootstrap;

    /** 当前连接通道：连接线程写、发送线程读，属跨线程发布，保留 volatile。 */
    private volatile Channel channel;

    /** 连接中标志：连接/重连线程写、业务线程读，属跨线程发布，保留 volatile。 */
    private volatile boolean connecting = false;

    /** 运行标志：启停线程写、业务线程读，属跨线程发布，保留 volatile。 */
    private volatile boolean running = false;

    // 虚拟线程框架
    private final VirtualThreadServerFramework virtualThreadFramework;

    /** 会话 ID：连接线程写、业务线程读，属跨线程发布，保留 volatile。 */
    private volatile long sessionId = -1;

    // 状态机
    private final RobotStateMachine stateMachine;

    private final EnumMap<RobotState, Runnable> stateActions;

    // 使用状态机管理的战斗子状态，不再需要单独的battleState字段
    private final List<Integer> heroCandidates = new CopyOnWriteArrayList<>();

    private final AtomicBoolean matchFlowStarted = new AtomicBoolean(false);

    private final AtomicBoolean battlePrepStarted = new AtomicBoolean(false);

    private final AtomicBoolean loadReported = new AtomicBoolean(false);

    private final AtomicBoolean battleSceneStarted = new AtomicBoolean(false);

    /** 是否已收到 EnterBattle 的服务端回包（HeroList / BattleStateChange 任一即可认为 EnterBattle 已被 Scene 线程处理） */
    private final AtomicBoolean enterBattleAcked = new AtomicBoolean(false);

    /** 最近 EnterBattle 发送时间：业务线程写、巡检线程读，属跨线程发布，保留 volatile。 */
    private volatile long lastEnterBattleSendTime = 0;

    /** Gate 令牌：登录线程写、业务线程读，属跨线程发布，保留 volatile。 */
    private volatile String gateToken = "token_placeholder";

    /** 当前战斗 ID：业务线程写、巡检/统计线程读，属跨线程发布，保留 volatile。 */
    private volatile long currentBattleId = -1L;

    /** 当前地图 ID：业务线程写、巡检/统计线程读，属跨线程发布，保留 volatile。 */
    private volatile int currentMapId = DEFAULT_MATCH_MAP;

    /** 玩家 GUID：登录线程写、业务线程读，属跨线程发布，保留 volatile。 */
    private volatile long userGuid = -1L;

    /** 玩家信息补全标志：登录线程写、业务线程读，属跨线程发布，保留 volatile。 */
    private volatile boolean userInfoCompleted;

    /** 已选英雄 ID：业务线程写、巡检/统计线程读，属跨线程发布，保留 volatile。 */
    private volatile int selectedHeroId = -1;

    /** 尝试选择英雄 ID：业务线程写、巡检/统计线程读，属跨线程发布，保留 volatile。 */
    private volatile int tryHeroId = -1;

    /** Battle 场景内已知对象（用于后续 AI/目标选择）。 */
    private final java.util.concurrent.ConcurrentHashMap<Long, GSToGC.GOAppear.AppearInfo> knownObjects =
        new java.util.concurrent.ConcurrentHashMap<>();

    // 统计信息
    private final AtomicLong messageCount = new AtomicLong(0);

    private final AtomicLong sendCount = new AtomicLong(0);

    private final AtomicLong recvCount = new AtomicLong(0);

    /** 最近心跳发送时间：心跳线程写、业务线程读，属跨线程发布，保留 volatile。 */
    private volatile long lastHeartbeatSentTime = 0;

    /** 最近心跳时间：心跳线程写、业务线程读，属跨线程发布，保留 volatile。 */
    private volatile long lastHeartbeatTime = 0;

    private final MessageHandlerScanner messageHandlerScanner;

    private final MessageDeserializerScanner messageDeserializerScanner;

    /** 本机器人专用异步 executor：线程名为 vt-robot-<robotId>-N，可在线程 dump 中归因。 */
    private final ExecutorService asyncExecutor;

    public NettyRobotClient(RobotClientConfig config, MessageHandlerScanner messageHandlerScanner,
        MessageDeserializerScanner messageDeserializerScanner) {
        this.config = config;
        this.robotId = config.getRobotId();
        this.messageHandlerScanner = messageHandlerScanner;
        this.messageDeserializerScanner = messageDeserializerScanner;
        this.asyncExecutor = VirtualExecutors.newVirtualPerTaskExecutor("robot-" + robotId);
        this.workerGroup = new NioEventLoopGroup(1);
        this.bootstrap = new Bootstrap();

        // 创建虚拟线程框架
        this.virtualThreadFramework = new VirtualThreadServerFramework(
            FrameworkServerType.ROBOT_CLIENT, messageDeserializerScanner);

        this.stateMachine = new RobotStateMachine();
        this.stateActions = initStateActions();

        initMessageHandlers();
        initBootstrap();
    }

    private EnumMap<RobotState, Runnable> initStateActions() {
        EnumMap<RobotState, Runnable> actions = new EnumMap<>(RobotState.class);
        actions.put(RobotState.LOGIN_SERVER, new StateActionTask(this, RobotState.LOGIN_SERVER));
        actions.put(RobotState.BALANCE_SERVER, new StateActionTask(this, RobotState.BALANCE_SERVER));
        actions.put(RobotState.GATE_SERVER, new StateActionTask(this, RobotState.GATE_SERVER));
        actions.put(RobotState.MATCHMAKING, new StateActionTask(this, RobotState.MATCHMAKING));
        actions.put(RobotState.BATTLE_PREPARATION, new StateActionTask(this, RobotState.BATTLE_PREPARATION));
        actions.put(RobotState.BATTLE_SCENE, new StateActionTask(this, RobotState.BATTLE_SCENE));
        return actions;
    }

    private void initMessageHandlers() {
        if (messageHandlerScanner != null) {
            messageHandlerScanner.registerHandlersForServerType(
                FrameworkServerType.ROBOT_CLIENT,
                this.virtualThreadFramework);
        } else {
            LOGGER.warn("MessageHandlerScanner is null, no handlers registered for robot {}", robotId);
        }
    }

    // Getter 方法
    public long getRobotId() {
        return robotId;
    }

    public RobotClientConfig getConfig() {
        return config;
    }

    public boolean isConnected() {
        return connected.get();
    }

    public void setConnected(boolean isConnected) {
        this.connected.set(isConnected);
        if (isConnected) {
            this.connectionTime = System.currentTimeMillis();
        }
    }

    public long getConnectionTime() {
        return connectionTime;
    }

    public void setConnectionTime(long connectionTime) {
        this.connectionTime = connectionTime;
    }

    private void initBootstrap() {
        bootstrap.group(workerGroup)
            .channel(NioSocketChannel.class)
            .handler(new RobotChannelInitializer(this));
    }

    private void executeStateAction(RobotState state) {
        Runnable action = stateActions.get(state);
        if (action != null) {
            action.run();
        }
    }

    private void transitionToState(RobotState state, boolean runAction) {
        stateMachine.switchTo(state);
        if (runAction) {
            executeStateAction(state);
        }
    }

    private void sendLoginRequest() {
        try {
            GCToLS.AskLogin askLogin = GCToLS.AskLogin.newBuilder()
                .setMsgid(GCToLS.MsgID.eMsgToLSFromGC_AskLogin)
                .setPlatform(config.getPlatformId())
                .setUin(config.getUsername())
                .setSessionid("token-" + System.currentTimeMillis())
                .build();
            sendMessage(MSG_ID_LS_LOGIN, askLogin);
            LOGGER.info("Robot {} sent login request to LS for user {}", robotId, config.getUsername());
        } catch (Exception e) {
            LOGGER.error("Robot {} failed to send LS login request", robotId, e);
        }
    }

    private void sendBalanceLoginRequest() {
        try {
            GCToBS.OneClinetLogin login = GCToBS.OneClinetLogin.newBuilder()
                .setMsgnum(GCToBS.MsgNum.eMsgToBSFromGC_OneClinetLogin)
                .setPlat(config.getPlatformId())
                .setUin(config.getUsername())
                .setSessionid("token-" + System.currentTimeMillis())
                .setLoginSuccess(1)
                .setNsid(0)
                .build();
            sendMessage(MSG_ID_BS_LOGIN, login);
            LOGGER.info("Robot {} sent login request to BS for user {}", robotId, config.getUsername());
        } catch (Exception e) {
            LOGGER.error("Robot {} failed to send BS login request", robotId, e);
        }
    }

    private void sendGateLoginRequest() {
        try {
            GCToCS.Login login = GCToCS.Login.newBuilder()
                .setMsgnum(GCToCS.MsgNum.eMsgToGSToCSFromGC_AskLogin)
                .setSdk(0)
                .setPlatform(config.getPlatformId())
                .setName(config.getUsername())
                .setPasswd(gateToken)
                .setIpaddress("127.0.0.1")
                .setEquimentid("device_id")
                .build();
            sendMessage(MSG_ID_GS_LOGIN, login);
            LOGGER.info("Robot {} sent login request to Gate for user {}", robotId, config.getUsername());
        } catch (Exception e) {
            LOGGER.error("Robot {} failed to send Gate login request", robotId, e);
        }
    }

    public CompletableFuture<Boolean> connectToLoginServer() {
        return connectToLoginServer(config.getLoginServerHost(), config.getLoginServerPort());
    }

    public CompletableFuture<Boolean> connectToLoginServer(String host, int port) {
        transitionToState(RobotState.LOGIN_SERVER, false);
        return connect(host, port);
    }

    public CompletableFuture<Boolean> connectToBalanceServer(String host, int port) {
        transitionToState(RobotState.BALANCE_SERVER, false);
        return connect(host, port);
    }

    public CompletableFuture<Boolean> connectToGateServer(String host, int port, String token) {
        if (token != null && !token.isEmpty()) {
            this.gateToken = token;
        }
        transitionToState(RobotState.GATE_SERVER, false);
        return connect(host, port);
    }

    public CompletableFuture<Boolean> connect(String host, int port) {
        if (connected.get() || connecting) {
            disconnect();
        }
        connecting = true;
        CompletableFuture<Boolean> future = new CompletableFuture<>();
        bootstrap.connect(host, port).addListener(new RobotConnectListener(this, host, port, future));
        return future;
    }

    public CompletableFuture<Boolean> connect() {
        return connectToLoginServer();
    }

    public void disconnect() {
        if (connected.get()) {
            connected.set(false);
            stopHeartbeat();
            if (sessionId != -1) {
                virtualThreadFramework.stopSession(sessionId);
                sessionId = -1;
            }
            if (channel != null) {
                channel.close();
            }
            LOGGER.info("Robot {} disconnected", robotId);
        }
    }

    public void shutdown() {
        disconnect();
        asyncExecutor.shutdownNow();
        workerGroup.shutdownGracefully();
    }

    public CompletableFuture<Void> sendMessage(int messageId, Object data) {
        if (!connected.get() || channel == null) {
            return CompletableFuture.failedFuture(new IllegalStateException("Not connected"));
        }
        CompletableFuture<Void> future = new CompletableFuture<>();
        try {
            NetUtils.sendMsg(channel, messageId, data);
            sendCount.incrementAndGet();
            future.complete(null);
        } catch (Exception e) {
            LOGGER.error("Robot {} failed to send message: {}", robotId, e.getMessage());
            future.completeExceptionally(e);
        }
        return future;
    }

    public void startHeartbeat() {
        if (running) {
            return;
        }
        running = true;
        lastHeartbeatSentTime = 0;
        LOGGER.info("Robot {} heartbeat loop started", robotId);
        asyncExecutor.submit(new RobotHeartbeatTask(this));
    }

    private void sendHeartbeat() throws Exception {
        long sendTime = System.currentTimeMillis();
        GCToSS.AskPingSS heartbeat = GCToSS.AskPingSS.newBuilder()
            .setMsgnum(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskPingSS)
            .setTime(sendTime)
            .build();
        sendMessage(MSG_ID_SS_HEARTBEAT, heartbeat).get();
        lastHeartbeatSentTime = sendTime;
        LOGGER.debug("Robot {} sent heartbeat request", robotId);
    }

    public void stopHeartbeat() {
        if (!running) {
            return;
        }
        running = false;
        lastHeartbeatSentTime = 0;
        LOGGER.info("Robot {} heartbeat loop stopped", robotId);
    }

    public void onHeartbeatReceived() {
        long receiveTime = System.currentTimeMillis();
        lastHeartbeatTime = receiveTime;
        recvCount.incrementAndGet();
        long roundTripMs = lastHeartbeatSentTime > 0 ? Math.max(0, receiveTime - lastHeartbeatSentTime) : -1;
        if (roundTripMs >= 0) {
            LOGGER.debug("Robot {} heartbeat acknowledged in {} ms", robotId, roundTripMs);
        } else {
            LOGGER.debug("Robot {} received heartbeat response", robotId);
        }
    }

    public long getMessageCount() {
        return messageCount.get();
    }

    public long getSendCount() {
        return sendCount.get();
    }

    public long getRecvCount() {
        return recvCount.get();
    }

    public long getLastHeartbeatTime() {
        return lastHeartbeatTime;
    }

    public long getLastHeartbeatSentTime() {
        return lastHeartbeatSentTime;
    }

    public void onUserBaseInfo(GSToGC.UserBaseInfo userInfo) {
        this.userGuid = userInfo.getGuid();
        this.userInfoCompleted = userInfo.hasNickname() && !userInfo.getNickname().isBlank();
        LOGGER.info("Robot {} Gate login success. GUID={} nickname={} level={} ",
            robotId, userGuid, userInfo.getName(), userInfo.getLevel());
        startHeartbeat();
        matchFlowStarted.set(false);
        transitionToState(RobotState.MATCHMAKING, true);
    }

    public void updateHeroList(List<Integer> heroIds) {
        heroCandidates.clear();
        heroCandidates.addAll(heroIds);
        // 收到 HeroList 视为 EnterBattle 已被 Scene 线程处理并返回
        enterBattleAcked.set(true);
        LOGGER.info("Robot {} received {} hero candidates (enterBattleAcked=true)", robotId, heroIds.size());
        if (LOGGER.isDebugEnabled()) {
            LOGGER.debug("Robot {} hero candidates sample: {}", robotId,
                heroIds.size() > 10 ? heroIds.subList(0, 10) : heroIds);
        }
    }

    public void onBattleBaseInfo(GSToGC.BattleBaseInfo info) {
        this.currentBattleId = info.getBattleid();
        this.currentMapId = info.getMapid();
        this.battlePrepStarted.set(false);
        this.loadReported.set(false);
        this.battleSceneStarted.set(false);
        this.enterBattleAcked.set(false);
        LOGGER.info("Robot {} assigned battle id {} map {} reconnect={} ",
            robotId, currentBattleId, currentMapId, info.getIfReconnect());
        transitionToState(RobotState.BATTLE_PREPARATION, true);
    }

    public void onBattleSeatInfo(GSToGC.BattleSeatPosInfo seatInfo) {
        LOGGER.debug("Robot {} seat info update: {} entries", robotId, seatInfo.getPosinfoCount());
    }

    public void onGoAppear(GSToGC.GOAppear appear) {
        if (appear == null) {
            return;
        }

        int added = 0;
        for (var info : appear.getInfoList()) {
            if (info == null || !info.hasObjguid()) {
                continue;
            }
            knownObjects.put(info.getObjguid(), info);
            added++;
        }

        LOGGER.info("Robot {} received GOAppear: added={}, totalKnown={} ", robotId, added, knownObjects.size());
    }

    public void onBattleStateChanged(GSToGC.BattleStateChange stateChange) {
        int state = stateChange.getState();
        // 收到 BattleStateChange 同样视为 EnterBattle 已完成
        if (enterBattleAcked.compareAndSet(false, true)) {
            LOGGER.info("Robot {} enter battle acked by BattleStateChange: state={}, timeLeft={}s", robotId, state,
                stateChange.hasStatetimeleft() ? stateChange.getStatetimeleft() : -1);
        } else {
            LOGGER.debug("Robot {} battle state -> {}", robotId, state);
        }

        if (state >= 4 && loadReported.compareAndSet(false, true)) {
            sendLoadBattleComplete();
        }
        if (state >= 5 && battleSceneStarted.compareAndSet(false, true)) {
            transitionToState(RobotState.BATTLE_SCENE, true);
        }
    }

    public void onTryChooseHero(GSToGC.TryToChooseHero chooseHero) {
        LOGGER.info("Robot {} seat {} should try hero {}", robotId, chooseHero.getPos(), chooseHero.getHeroid());

        // 更新尝试选择的英雄ID
        tryHeroId = chooseHero.getHeroid();

        // C++ 逻辑：处理尝试选择英雄的响应
        BattleSubState currentSubState = stateMachine.getBattleSubState();
        if (currentSubState == BattleSubState.ASK_TRY_TO_SELECT_HERO) {
            // 服务端已响应，按 C++ 逻辑先切到 failed 状态
            stateMachine.transitionBattleState(BattleSubState.ASK_TRY_TO_SELECT_HERO_FAILED);
        }

        // 模拟C++的状态转换逻辑 - transition to OK state
        if (stateMachine.getBattleSubState() == BattleSubState.ASK_TRY_TO_SELECT_HERO_FAILED) {
            stateMachine.transitionBattleState(BattleSubState.ASK_TRY_TO_SELECT_HERO_OK);
        }

        LOGGER.info("Robot {} try select hero response handled, subState: {}",
            robotId, stateMachine.getBattleSubState());
    }

    public void onHeroInfo(GSToGC.HeroInfo info) {
        if (info.hasHeroposinfo()) {
            selectedHeroId = info.getHeroposinfo().getHeroid();
            LOGGER.info("Robot {} hero confirmed: {}", robotId, selectedHeroId);

            // C++ 逻辑：处理确认选择英雄的响应
            BattleSubState currentSubState = stateMachine.getBattleSubState();
            if (currentSubState == BattleSubState.ASK_SELECT_HERO) {
                // 服务端已响应，按 C++ 逻辑先切到 failed 状态
                stateMachine.transitionBattleState(BattleSubState.ASK_SELECT_HERO_FAILED);
            }

            // 模拟C++的状态转换逻辑 - transition to OK state
            if (stateMachine.getBattleSubState() == BattleSubState.ASK_SELECT_HERO_FAILED) {
                stateMachine.transitionBattleState(BattleSubState.ASK_SELECT_HERO_OK);
            }

            LOGGER.info("Robot {} select hero response handled, subState: {}, selectedHeroId: {}",
                robotId, stateMachine.getBattleSubState(), selectedHeroId);
        }
    }

    public void onBattleFinished(GSToGC.BattleFinish finish) {
        LOGGER.info("Robot {} battle {} finished", robotId, currentBattleId);
        resetRuntimeFlags();
        matchFlowStarted.set(false);
        transitionToState(RobotState.MATCHMAKING, true);
    }

    public Long getBattleId() {
        return currentBattleId;
    }

    public void onHpChanged(GSToGC.HPChange change) {
        if (change.getGuid() == userGuid) {
            LOGGER.debug("Robot {} HP -> {}", robotId, change.getHp());
        }
    }

    public void onMpChanged(GSToGC.MpChange change) {
        if (change.getGuid() == userGuid) {
            LOGGER.debug("Robot {} MP -> {}", robotId, change.getMp());
        }
    }

    public void handleAskRet(GSToGC.AskRet askRet) {
        int askId = askRet.getAskid();
        int error = askRet.getErrorcode();
        if (error == 0) {
            LOGGER.debug("Robot {} AskRet success for msg {}", robotId, askId);
        } else {
            LOGGER.warn("Robot {} AskRet failed, msg {} error {}", robotId, askId, error);
        }
    }

    private void startMatchmakingFlow() {
        if (!matchFlowStarted.compareAndSet(false, true)) {
            LOGGER.debug("Robot {} matchmaking flow already started", robotId);
            return;
        }
        runAsync("matchmaking", new MatchmakingFlowTask(this));
    }

    private void prepareBattleFlow() {
        if (!battlePrepStarted.compareAndSet(false, true)) {
            return;
        }
        runAsync("battle-prep", new BattlePrepFlowTask(this));
    }

    private void startBattleSceneFlow() {
        runAsync("battle-scene", new BattleSceneFlowTask(this));
    }

    private void sendCompleteUserInfo() {
        GCToCS.CompleteInfo info = GCToCS.CompleteInfo.newBuilder()
            .setMsgnum(GCToCS.MsgNum.eMsgToGSToCSFromGC_AskComleteUserInfo)
            .setNickname(config.getNickname() == null ? ("Robot" + robotId) : config.getNickname())
            .setHeadid(config.getHeaderId())
            .setSex(config.getSex())
            .build();
        sendMessage(MSG_ID_GS_COMPLETE_INFO, info);
        userInfoCompleted = true;
        LOGGER.info("Robot {} submitted complete user info", robotId);
    }

    private void sendCreateMatchTeamRequest() {
        GCToCS.AskCreateMatchTeam msg = GCToCS.AskCreateMatchTeam.newBuilder()
            .setMsgnum(GCToCS.MsgNum.eMsgToGSToCSFromGC_AskCreateMatchTeam)
            .setMatchtype(1)
            .setMapid(currentMapId)
            .build();
        sendMessage(MSG_ID_GS_CREATE_MATCH_TEAM, msg);
        LOGGER.info("Robot {} requested match team", robotId);
    }

    private void sendStartMatchRequest() {
        GCToCS.AskStartMatch msg = GCToCS.AskStartMatch.newBuilder()
            .setMsgnum(GCToCS.MsgNum.eMsgToGSToCSFromGC_AskStartMatch)
            .build();
        sendMessage(MSG_ID_GS_START_MATCH, msg);
        LOGGER.info("Robot {} requested start match", robotId);
    }

    private void sendEnterBattleRequest() {
        if (currentBattleId <= 0) {
            LOGGER.warn("Robot {} cannot enter battle, invalid battle id", robotId);
            return;
        }
        long now = System.currentTimeMillis();
        GCToSS.AskEnterBattle msg = GCToSS.AskEnterBattle.newBuilder()
            .setMsgnum(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskEnterBattle)
            .setClientTime(now)
            .setBattleid(currentBattleId)
            .build();
        sendMessage(MSG_ID_SS_ENTER_BATTLE, msg);
        lastEnterBattleSendTime = now;
        LOGGER.info("Robot {} requested enter battle {} (sessionId={}, clientTime={})", robotId, currentBattleId,
            sessionId, now);
    }

    private void sendTrySelectHero() {
        // 检查当前是否处于可选的英雄状态
        RobotState currentState = stateMachine.getCurrentState();
        if (currentState != RobotState.BATTLE_SCENE && currentState != RobotState.BATTLE_PREPARATION) {
            LOGGER.warn("Robot {} cannot try select hero while in state {}", robotId, currentState);
            return;
        }

        // 检查当前战斗子状态
        BattleSubState currentSubState = stateMachine.getBattleSubState();
        if (currentSubState == BattleSubState.ASK_TRY_TO_SELECT_HERO) {
            // 已经发过 TrySelectHero（在途），避免重复发送造成噪声
            LOGGER.debug("Robot {} try select hero already in-flight, skip", robotId);
            return;
        }
        if (currentSubState != BattleSubState.NONE &&
            currentSubState != BattleSubState.ASK_TRY_TO_SELECT_HERO_FAILED) {
            LOGGER.debug("Robot {} skip try select hero due to battle sub-state: {}", robotId, currentSubState);
            return;
        }

        int heroId = selectHeroFromPool();
        if (heroId == -1) {
            stateMachine.transitionBattleState(BattleSubState.ASK_TRY_TO_SELECT_HERO_FAILED);
            return;
        }

        // C++ 逻辑：英雄ID需要加上10000
        int finalHeroId = 10000 + heroId;

        GCToSS.TrySeleceHero msg = GCToSS.TrySeleceHero.newBuilder()
            .setMsgnum(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskTrySelectHero)
            .setHeroid(finalHeroId)
            .build();
        sendMessage(MSG_ID_SS_TRY_SELECT_HERO, msg);

        // 通过状态机流转到尝试选择英雄的子状态
        stateMachine.transitionBattleState(BattleSubState.ASK_TRY_TO_SELECT_HERO);
        tryHeroId = finalHeroId;

        LOGGER.info("Robot {} try select hero {}", robotId, finalHeroId);
    }

    private void sendSelectHero() {
        // 检查当前是否处于可选的英雄状态
        RobotState currentState = stateMachine.getCurrentState();
        if (currentState != RobotState.BATTLE_SCENE && currentState != RobotState.BATTLE_PREPARATION) {
            LOGGER.warn("Robot {} cannot select hero while in state {}", robotId, currentState);
            return;
        }

        // 检查当前战斗子状态——必须先成功执行过 try select
        BattleSubState currentSubState = stateMachine.getBattleSubState();
        if (currentSubState != BattleSubState.ASK_TRY_TO_SELECT_HERO_OK) {
            LOGGER.warn("Robot {} invalid battle sub-state for select hero: {}", robotId, currentSubState);
            stateMachine.transitionBattleState(BattleSubState.ASK_SELECT_HERO_FAILED);
            return;
        }

        int heroId = tryHeroId > 0 ? tryHeroId : selectedHeroId;
        if (heroId <= 0) {
            heroId = selectHeroFromPool();
        }

        if (heroId == -1) {
            stateMachine.transitionBattleState(BattleSubState.ASK_SELECT_HERO_FAILED);
            return;
        }

        // C++ 逻辑：英雄ID需要加上10000
        int finalHeroId = 10000 + (heroId > 10000 ? heroId - 10000 : heroId);

        GCToSS.SelectHero msg = GCToSS.SelectHero.newBuilder()
            .setMsgnum(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskSelectHero)
            .setHeroid(finalHeroId)
            .build();
        sendMessage(MSG_ID_SS_SELECT_HERO, msg);

        // 通过状态机流转到确认选择英雄的子状态
        stateMachine.transitionBattleState(BattleSubState.ASK_SELECT_HERO);
        selectedHeroId = finalHeroId;

        LOGGER.info("Robot {} confirmed hero {}", robotId, finalHeroId);
    }

    private void sendLoadBattleComplete() {
        GCToSS.LoadComplete msg = GCToSS.LoadComplete.newBuilder()
            .setMsgnum(GCToSS.MsgNum.eMsgToGSToSSFromGC_ReportLoadBattleComplete)
            .build();
        sendMessage(MSG_ID_SS_LOAD_COMPLETE, msg);
        LOGGER.info("Robot {} reported battle load complete", robotId);
    }

    private void sendMoveCommand() {
        GCToSS.Pos pos = GCToSS.Pos.newBuilder()
            .setX(ThreadLocalRandom.current().nextFloat(-5f, 5f))
            .setZ(ThreadLocalRandom.current().nextFloat(-5f, 5f))
            .build();
        GCToSS.MoveTar move = GCToSS.MoveTar.newBuilder()
            .setMsgnum(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMovePos)
            .setPos(pos)
            .build();
        sendMessage(MSG_ID_SS_MOVE_POS, move);
        LOGGER.debug("Robot {} sent move command", robotId);
    }

    private void sendUseSkillCommand() {
        GCToSS.UseSkill skill = GCToSS.UseSkill.newBuilder()
            .setMsgnum(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseSkill)
            .setSkillid(1001)
            .build();
        sendMessage(MSG_ID_SS_USE_SKILL, skill);
        LOGGER.debug("Robot {} sent use skill command", robotId);
    }

    private int selectHeroFromPool() {
        if (heroCandidates.isEmpty()) {
            LOGGER.warn("Robot {} has no hero candidates", robotId);
            return -1;
        }
        int index = ThreadLocalRandom.current().nextInt(heroCandidates.size());
        return heroCandidates.get(index);
    }

    private void runAsync(String taskName, Runnable task) {
        asyncExecutor.submit(new AsyncTaskRunner(this, taskName, task));
    }

    private void sleepSilently(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void resetRuntimeFlags() {
        matchFlowStarted.set(false);
        battlePrepStarted.set(false);
        loadReported.set(false);
        battleSceneStarted.set(false);
    }

    /** 按状态分派动作（对齐原方法引用表，替代 lambda / enum-switch）。 */
    void dispatchStateAction(RobotState state) {
        if (state == RobotState.LOGIN_SERVER) {
            sendLoginRequest();
        } else if (state == RobotState.BALANCE_SERVER) {
            sendBalanceLoginRequest();
        } else if (state == RobotState.GATE_SERVER) {
            sendGateLoginRequest();
        } else if (state == RobotState.MATCHMAKING) {
            startMatchmakingFlow();
        } else if (state == RobotState.BATTLE_PREPARATION) {
            prepareBattleFlow();
        } else if (state == RobotState.BATTLE_SCENE) {
            startBattleSceneFlow();
        }
    }

    /** 初始化 channel pipeline（对齐原 ChannelInitializer 匿名内部类逻辑）。 */
    void initChannelPipeline(SocketChannel ch) {
        ChannelPipeline pipeline = ch.pipeline();
        pipeline.addLast("idleStateHandler", new IdleStateHandler(0, 0, 30, TimeUnit.SECONDS));
        NetUtils.addNettyCodec(pipeline);
        pipeline.addLast("virtualThreadHandler", new RobotChannelInboundHandler(this));
    }

    /** 连接建立回调（对齐原 channelActive 逻辑）。 */
    void onChannelActive(ChannelHandlerContext ctx) {
        ctx.channel().attr(CLIENT_KEY).set(this);
        virtualThreadFramework.startSession(ctx, new RobotSessionCallback(this));
    }

    /** 会话 ID 回调入口：由框架状态 owner 线程在生成会话后调用。 */
    void onSessionStarted(long newSessionId) {
        sessionId = newSessionId;
        LOGGER.info("Robot {} connected with session ID: {}", robotId, sessionId);
        executeStateAction(stateMachine.getCurrentState());
    }

    /** 收到消息的回调（对齐原 channelRead 逻辑）。 */
    void onChannelRead(ChannelHandlerContext ctx, Object msg) {
        if (msg instanceof io.netty.buffer.ByteBuf byteBuf) {
            try {
                int readableBytes = byteBuf.readableBytes();
                if (readableBytes < 4) {
                    return;
                }
                int messageId = byteBuf.readIntLE();
                byte[] messageContent = new byte[readableBytes - 4];
                byteBuf.readBytes(messageContent);
                messageCount.incrementAndGet();
                virtualThreadFramework.submitMessage(sessionId, messageId, messageContent);
            } finally {
                byteBuf.release();
            }
        } else {
            ctx.fireChannelRead(msg);
        }
    }

    /** 连接断开回调（对齐原 channelInactive 逻辑）。 */
    void onChannelInactive(ChannelHandlerContext ctx) {
        if (sessionId != -1) {
            virtualThreadFramework.stopSession(sessionId);
            LOGGER.info("Robot {} disconnected with session ID: {}", robotId, sessionId);
            sessionId = -1;
        }
        setConnected(false);
        resetRuntimeFlags();
    }

    /** 连接异常回调（对齐原 exceptionCaught 逻辑）。 */
    void onChannelException(ChannelHandlerContext ctx, Throwable cause) {
        LOGGER.error("Robot {} connection error", robotId, cause);
        setConnected(false);
        ctx.close();
    }

    /** 连接结果回调（对齐原 addListener lambda 逻辑）。 */
    void onConnectComplete(ChannelFuture channelFuture, String host, int port,
        CompletableFuture<Boolean> future) {
        connecting = false;
        if (channelFuture.isSuccess()) {
            channel = channelFuture.channel();
            connected.set(true);
            setConnectionTime(System.currentTimeMillis());
            LOGGER.info("Robot {} connected to server {}:{}", robotId, host, port);
            future.complete(true);
        } else {
            LOGGER.error("Robot {} failed to connect to {}:{}: {}", robotId, host, port,
                channelFuture.cause().getMessage());
            future.complete(false);
        }
    }

    /** 心跳循环（对齐原 heartbeat lambda 逻辑）。 */
    void runHeartbeatLoop() {
        try {
            while (running && connected.get()) {
                try {
                    Thread.sleep(5000);
                    sendHeartbeat();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                } catch (Exception e) {
                    LOGGER.error("Robot {} heartbeat error", robotId, e);
                }
            }
        } catch (Throwable t) {
            LOGGER.error("Robot {} heartbeat loop stopped unexpectedly", robotId, t);
        }
    }

    /** 匹配流程（对齐原 matchmaking lambda 逻辑）。 */
    void runMatchmakingFlow() {
        try {
            if (!userInfoCompleted) {
                sendCompleteUserInfo();
                sleepSilently(300);
            }
            sendCreateMatchTeamRequest();
            sleepSilently(300);
            sendStartMatchRequest();
        } catch (Exception e) {
            LOGGER.error("Robot {} matchmaking flow failed", robotId, e);
        }
    }

    /** 战斗准备流程（对齐原 battle-prep lambda 逻辑）。 */
    void runBattlePrepFlow() {
        try {
            sendEnterBattleRequest();
            long enterAckDeadline = System.currentTimeMillis() + 5000;
            while (System.currentTimeMillis() < enterAckDeadline) {
                if (enterBattleAcked.get()) {
                    break;
                }
                sleepSilently(50);
            }
            if (!enterBattleAcked.get()) {
                LOGGER.warn(
                    "Robot {} enter battle ack timeout ({}ms). Will retry EnterBattle once before trySelect.",
                    robotId, 5000);
                sendEnterBattleRequest();
                long retryDeadline = System.currentTimeMillis() + 3000;
                while (System.currentTimeMillis() < retryDeadline) {
                    if (enterBattleAcked.get()) {
                        break;
                    }
                    sleepSilently(50);
                }
            }
            if (!enterBattleAcked.get()) {
                LOGGER.warn("Robot {} enter battle still not acked. Skip try/select hero to avoid false timeouts.",
                    robotId);
                return;
            }
            sendTrySelectHero();
            long trySelectDeadline = System.currentTimeMillis() + 3000;
            while (System.currentTimeMillis() < trySelectDeadline) {
                if (stateMachine.getBattleSubState() == BattleSubState.ASK_TRY_TO_SELECT_HERO_OK) {
                    break;
                }
                sleepSilently(100);
            }
            BattleSubState currentSubState = stateMachine.getBattleSubState();
            if (currentSubState == BattleSubState.ASK_TRY_TO_SELECT_HERO_OK) {
                sendSelectHero();
            } else {
                LOGGER.warn("Robot {} skip select hero due to try select failed or timeout, subState: {}", robotId,
                    currentSubState);
            }
        } catch (Exception e) {
            LOGGER.error("Robot {} battle preparation failed", robotId, e);
        }
    }

    /** 战斗场景动作（对齐原 battle-scene lambda 逻辑）。 */
    void runBattleSceneFlow() {
        try {
            sendMoveCommand();
            sleepSilently(500);
            sendUseSkillCommand();
        } catch (Exception e) {
            LOGGER.error("Robot {} battle scene action failed", robotId, e);
        }
    }

    /** 异步任务执行体（对齐原 runAsync 内部 lambda 逻辑）。 */
    void runAsyncBody(String taskName, Runnable task) {
        try {
            task.run();
        } catch (Throwable t) {
            LOGGER.error("Robot {} async task {} failed", robotId, taskName, t);
        }
    }
}
