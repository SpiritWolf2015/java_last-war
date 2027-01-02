package com.gzc.just.play.last.war.robotclient;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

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

import com.gzc.just.play.last.war.common.actor.ProcessStateChannel;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.handler.FrameworkServerType;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.common.scanner.MessageDeserializerScanner;
import com.gzc.just.play.last.war.common.scanner.MessageHandlerScanner;
import com.gzc.just.play.last.war.common.tcpsession.VirtualThreadServerFramework;
import com.gzc.just.play.last.war.common.thread.VirtualExecutors;
import com.gzc.just.play.last.war.protobuf.gc.gctobs.GCToBS;
import com.gzc.just.play.last.war.protobuf.gc.gctocs.GCToCS;
import com.gzc.just.play.last.war.protobuf.gc.gctols.GCToLS;
import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.robotclient.global.RobotCommandSink;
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

    private boolean connected = false;

        /** 仅由 robot 全局 actor 线程独占读写。 */
    private long connectionTime = 0;

    // 网络组件
    private final EventLoopGroup workerGroup;

    private final Bootstrap bootstrap;

        /** 仅由 robot 全局 actor 线程独占读写。 */
    private Channel channel;

        /** 仅由 robot 全局 actor 线程独占读写。 */
    private boolean connecting = false;

        /** 仅由 robot 全局 actor 线程独占读写。 */
    private boolean running = false;

    // 虚拟线程框架
    private final VirtualThreadServerFramework virtualThreadFramework;

        /** 仅由 robot 全局 actor 线程独占读写。 */
    private long sessionId = -1;

    // 状态机
    private final RobotStateMachine stateMachine;

    private final EnumMap<RobotState, Runnable> stateActions;

    // 使用状态机管理的战斗子状态，不再需要单独的battleState字段
    private final List<Integer> heroCandidates = new ArrayList<>();

    private boolean matchFlowStarted = false;

    private boolean battlePrepStarted = false;

    private boolean loadReported = false;

    private boolean battleSceneStarted = false;

    /** 是否已收到 EnterBattle 的服务端回包（HeroList / BattleStateChange 任一即可认为 EnterBattle 已被 Scene 线程处理） */
    private boolean enterBattleAcked = false;

        /** 仅由 robot 全局 actor 线程独占读写。 */
    private long lastEnterBattleSendTime = 0;

        /** 仅由 robot 全局 actor 线程独占读写。 */
    private String gateToken = "token_placeholder";

        /** 仅由 robot 全局 actor 线程独占读写。 */
    private long currentBattleId = -1L;

        /** 仅由 robot 全局 actor 线程独占读写。 */
    private int currentMapId = DEFAULT_MATCH_MAP;

        /** 仅由 robot 全局 actor 线程独占读写。 */
    private long userGuid = -1L;

        /** 仅由 robot 全局 actor 线程独占读写。 */
    private boolean userInfoCompleted;

        /** 仅由 robot 全局 actor 线程独占读写。 */
    private int selectedHeroId = -1;

        /** 仅由 robot 全局 actor 线程独占读写。 */
    private int tryHeroId = -1;

    /** Battle 场景内已知对象（用于后续 AI/目标选择）。 */
    private final Map<Long, GSToGC.GOAppear.AppearInfo> knownObjects = new HashMap<>();

    // 统计信息
    private long messageCount = 0L;

    private long sendCount = 0L;

    private long recvCount = 0L;

        /** 仅由 robot 全局 actor 线程独占读写。 */
    private long lastHeartbeatSentTime = 0;

        /** 仅由 robot 全局 actor 线程独占读写。 */
    private long lastHeartbeatTime = 0;

    private final MessageHandlerScanner messageHandlerScanner;

    private final MessageDeserializerScanner messageDeserializerScanner;

    /** 本机器人专用异步 executor 字段 SHALL 保留（形态锁），运行期不再提交任务。 */
    private final ExecutorService asyncExecutor;

    /** 状态唯一 owner 命令通道，由 RobotClient 在构造后显式注入。 */
    private ProcessStateChannel stateChannel;

    /** tick 驱动注册通道，由 RobotClient 在构造后显式注入。 */
    private RobotCommandSink tickSink;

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

    /** 由 RobotClient 在构造后显式注入唯一 owner 命令通道与 tick 驱动通道。 */
    public void configureStateChannel(ProcessStateChannel stateChannel, RobotCommandSink tickSink) {
        this.stateChannel = stateChannel;
        this.tickSink = tickSink;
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
        return connected;
    }

    void setConnectedInOwnerThread(boolean isConnected) {
        this.connected = isConnected;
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

    public CompletableFuture<Boolean> connectToLoginServerInOwnerThread() {
        return connectToLoginServer(config.getLoginServerHost(), config.getLoginServerPort());
    }

    void connectToLoginServerInOwnerThread(String host, int port, CompletableFuture<Boolean> future) {
        transitionToState(RobotState.LOGIN_SERVER, false);
        connectInOwnerThread(host, port, future);
    }

    void connectToBalanceServerInOwnerThread(String host, int port, CompletableFuture<Boolean> future) {
        transitionToState(RobotState.BALANCE_SERVER, false);
        connectInOwnerThread(host, port, future);
    }

    void connectToGateServerInOwnerThread(String host, int port, String token,
        CompletableFuture<Boolean> future) {
        if (token != null && !token.isEmpty()) {
            this.gateToken = token;
        }
        transitionToState(RobotState.GATE_SERVER, false);
        connectInOwnerThread(host, port, future);
    }

    void connectInOwnerThread(String host, int port, CompletableFuture<Boolean> future) {
        if (connected || connecting) {
            disconnectInOwnerThread();
        }
        connecting = true;
        bootstrap.connect(host, port).addListener(new RobotConnectListener(this, host, port, future));
    }

    public void disconnectInOwnerThread() {
        if (connected) {
            connected = false;
            stopHeartbeatInOwnerThread();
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

    public void shutdownInOwnerThread() {
        disconnectInOwnerThread();
        asyncExecutor.shutdownNow();
        workerGroup.shutdownGracefully();
    }

    public CompletableFuture<Void> sendMessage(int messageId, Object data) {
        if (!connected || channel == null) {
            return CompletableFuture.failedFuture(new IllegalStateException("Not connected"));
        }
        CompletableFuture<Void> future = new CompletableFuture<>();
        try {
            NetUtils.sendMsg(channel, messageId, data);
            sendCount++;
            future.complete(null);
        } catch (Exception e) {
            LOGGER.error("Robot {} failed to send message: {}", robotId, e.getMessage());
            future.completeExceptionally(e);
        }
        return future;
    }

    public void startHeartbeatInOwnerThread() {
        if (running) {
            return;
        }
        running = true;
        lastHeartbeatSentTime = 0;
        LOGGER.info("Robot {} heartbeat loop started", robotId);
        tickSink.registerPeriodicTask(5000L, new RobotHeartbeatTickTask(this));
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

    public void stopHeartbeatInOwnerThread() {
        if (!running) {
            return;
        }
        running = false;
        lastHeartbeatSentTime = 0;
        LOGGER.info("Robot {} heartbeat loop stopped", robotId);
    }

    public void onHeartbeatReceivedInOwnerThread() {
        long receiveTime = System.currentTimeMillis();
        lastHeartbeatTime = receiveTime;
        recvCount++;
        long roundTripMs = lastHeartbeatSentTime > 0 ? Math.max(0, receiveTime - lastHeartbeatSentTime) : -1;
        if (roundTripMs >= 0) {
            LOGGER.debug("Robot {} heartbeat acknowledged in {} ms", robotId, roundTripMs);
        } else {
            LOGGER.debug("Robot {} received heartbeat response", robotId);
        }
    }

    public long getMessageCount() {
        return messageCount;
    }

    public long getSendCount() {
        return sendCount;
    }

    public long getRecvCount() {
        return recvCount;
    }

    public long getLastHeartbeatTime() {
        return lastHeartbeatTime;
    }

    public long getLastHeartbeatSentTime() {
        return lastHeartbeatSentTime;
    }

    public void onUserBaseInfoInOwnerThread(GSToGC.UserBaseInfo userInfo) {
        this.userGuid = userInfo.getGuid();
        this.userInfoCompleted = userInfo.hasNickname() && !userInfo.getNickname().isBlank();
        LOGGER.info("Robot {} Gate login success. GUID={} nickname={} level={} ",
            robotId, userGuid, userInfo.getName(), userInfo.getLevel());
        startHeartbeatInOwnerThread();
        matchFlowStarted = false;
        transitionToState(RobotState.MATCHMAKING, true);
    }

    public void updateHeroListInOwnerThread(List<Integer> heroIds) {
        heroCandidates.clear();
        heroCandidates.addAll(heroIds);
        // 收到 HeroList 视为 EnterBattle 已被 Scene 线程处理并返回
        enterBattleAcked = true;
        LOGGER.info("Robot {} received {} hero candidates (enterBattleAcked=true)", robotId, heroIds.size());
        if (LOGGER.isDebugEnabled()) {
            LOGGER.debug("Robot {} hero candidates sample: {}", robotId,
                heroIds.size() > 10 ? heroIds.subList(0, 10) : heroIds);
        }
    }

    public void onBattleBaseInfoInOwnerThread(GSToGC.BattleBaseInfo info) {
        this.currentBattleId = info.getBattleid();
        this.currentMapId = info.getMapid();
        this.battlePrepStarted = false;
        this.loadReported = false;
        this.battleSceneStarted = false;
        this.enterBattleAcked = false;
        LOGGER.info("Robot {} assigned battle id {} map {} reconnect={} ",
            robotId, currentBattleId, currentMapId, info.getIfReconnect());
        transitionToState(RobotState.BATTLE_PREPARATION, true);
    }

    public void onBattleSeatInfoInOwnerThread(GSToGC.BattleSeatPosInfo seatInfo) {
        LOGGER.debug("Robot {} seat info update: {} entries", robotId, seatInfo.getPosinfoCount());
    }

    public void onGoAppearInOwnerThread(GSToGC.GOAppear appear) {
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

    public void onBattleStateChangedInOwnerThread(GSToGC.BattleStateChange stateChange) {
        int state = stateChange.getState();
        // 收到 BattleStateChange 同样视为 EnterBattle 已完成
        if (!enterBattleAcked) {
            enterBattleAcked = true;
            LOGGER.info("Robot {} enter battle acked by BattleStateChange: state={}, timeLeft={}s", robotId, state,
                stateChange.hasStatetimeleft() ? stateChange.getStatetimeleft() : -1);
        } else {
            LOGGER.debug("Robot {} battle state -> {}", robotId, state);
        }

        if (state >= 4 && !loadReported) {
            loadReported = true;
            sendLoadBattleComplete();
        }
        if (state >= 5 && !battleSceneStarted) {
            battleSceneStarted = true;
            transitionToState(RobotState.BATTLE_SCENE, true);
        }
    }

    public void onTryChooseHeroInOwnerThread(GSToGC.TryToChooseHero chooseHero) {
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

    public void onHeroInfoInOwnerThread(GSToGC.HeroInfo info) {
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

    public void onBattleFinishedInOwnerThread(GSToGC.BattleFinish finish) {
        LOGGER.info("Robot {} battle {} finished", robotId, currentBattleId);
        resetRuntimeFlags();
        matchFlowStarted = false;
        transitionToState(RobotState.MATCHMAKING, true);
    }

    public Long getBattleId() {
        return currentBattleId;
    }

    public void onHpChangedInOwnerThread(GSToGC.HPChange change) {
        if (change.getGuid() == userGuid) {
            LOGGER.debug("Robot {} HP -> {}", robotId, change.getHp());
        }
    }

    public void onMpChangedInOwnerThread(GSToGC.MpChange change) {
        if (change.getGuid() == userGuid) {
            LOGGER.debug("Robot {} MP -> {}", robotId, change.getMp());
        }
    }

    public void handleAskRetInOwnerThread(GSToGC.AskRet askRet) {
        int askId = askRet.getAskid();
        int error = askRet.getErrorcode();
        if (error == 0) {
            LOGGER.debug("Robot {} AskRet success for msg {}", robotId, askId);
        } else {
            LOGGER.warn("Robot {} AskRet failed, msg {} error {}", robotId, askId, error);
        }
    }

    private void startMatchmakingFlow() {
        if (matchFlowStarted) {
            LOGGER.debug("Robot {} matchmaking flow already started", robotId);
            return;
        }
        matchFlowStarted = true;
        runAsyncInOwnerThread("matchmaking");
    }

    private void prepareBattleFlow() {
        if (battlePrepStarted) {
            return;
        }
        battlePrepStarted = true;
        runAsyncInOwnerThread("battle-prep");
    }

    private void startBattleSceneFlow() {
        runAsyncInOwnerThread("battle-scene");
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

    private void resetRuntimeFlags() {
        matchFlowStarted = false;
        battlePrepStarted = false;
        loadReported = false;
        battleSceneStarted = false;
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
    void onChannelActiveInOwnerThread(ChannelHandlerContext ctx) {
        ctx.channel().attr(CLIENT_KEY).set(this);
        virtualThreadFramework.startSession(ctx, new RobotSessionCallback(this));
    }

    /** 会话 ID 回调入口：由框架状态 owner 线程在生成会话后调用。 */
    void onSessionStartedInOwnerThread(long newSessionId) {
        sessionId = newSessionId;
        LOGGER.info("Robot {} connected with session ID: {}", robotId, sessionId);
        executeStateAction(stateMachine.getCurrentState());
    }

    /** 收到消息的回调：Netty 线程内读完 bytes，只投递消息 ID 与字节快照。 */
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
                submitAction(ACTION_ON_CHANNEL_READ, messageId, messageContent);
            } finally {
                byteBuf.release();
            }
        } else {
            ctx.fireChannelRead(msg);
        }
    }

    void onChannelReadInOwnerThread(int messageId, byte[] messageContent) {
        messageCount++;
        virtualThreadFramework.submitMessage(sessionId, messageId, messageContent);
    }

    /** 连接断开回调（对齐原 channelInactive 逻辑）。 */
    void onChannelInactiveInOwnerThread(ChannelHandlerContext ctx) {
        if (sessionId != -1) {
            virtualThreadFramework.stopSession(sessionId);
            LOGGER.info("Robot {} disconnected with session ID: {}", robotId, sessionId);
            sessionId = -1;
        }
        setConnectedInOwnerThread(false);
        resetRuntimeFlags();
    }

    /** 连接异常回调（对齐原 exceptionCaught 逻辑）。 */
    void onChannelExceptionInOwnerThread(ChannelHandlerContext ctx, Throwable cause) {
        LOGGER.error("Robot {} connection error", robotId, cause);
        setConnectedInOwnerThread(false);
        ctx.close();
    }

    /** 连接结果回调（对齐原 addListener lambda 逻辑）。 */
    void onConnectCompleteInOwnerThread(ChannelFuture channelFuture, String host, int port,
        CompletableFuture<Boolean> future) {
        connecting = false;
        if (channelFuture.isSuccess()) {
            channel = channelFuture.channel();
            connected = true;
            setConnectionTime(System.currentTimeMillis());
            LOGGER.info("Robot {} connected to server {}:{}", robotId, host, port);
            future.complete(true);
        } else {
            LOGGER.error("Robot {} failed to connect to {}:{}: {}", robotId, host, port,
                channelFuture.cause().getMessage());
            future.complete(false);
        }
    }

    // 动作编号：命令体按编号分派，SHALL NOT 用 lambda / 方法引用 / 匿名类
    private static final int ACTION_ON_CHANNEL_ACTIVE = 1;
    private static final int ACTION_ON_CHANNEL_READ = 2;
    private static final int ACTION_ON_CHANNEL_INACTIVE = 3;
    private static final int ACTION_ON_CHANNEL_EXCEPTION = 4;
    private static final int ACTION_ON_CONNECT_COMPLETE = 5;
    private static final int ACTION_ON_SESSION_STARTED = 6;
    private static final int ACTION_ON_HEARTBEAT_RECEIVED = 7;
    private static final int ACTION_ON_USER_BASE_INFO = 8;
    private static final int ACTION_UPDATE_HERO_LIST = 9;
    private static final int ACTION_ON_BATTLE_BASE_INFO = 10;
    private static final int ACTION_ON_BATTLE_SEAT_INFO = 11;
    private static final int ACTION_ON_GO_APPEAR = 12;
    private static final int ACTION_ON_BATTLE_STATE_CHANGED = 13;
    private static final int ACTION_ON_TRY_CHOOSE_HERO = 14;
    private static final int ACTION_ON_HERO_INFO = 15;
    private static final int ACTION_ON_BATTLE_FINISHED = 16;
    private static final int ACTION_ON_HP_CHANGED = 17;
    private static final int ACTION_ON_MP_CHANGED = 18;
    private static final int ACTION_HANDLE_ASK_RET = 19;
    private static final int ACTION_START_HEARTBEAT = 20;
    private static final int ACTION_STOP_HEARTBEAT = 21;
    private static final int ACTION_DISCONNECT = 22;
    private static final int ACTION_SHUTDOWN = 23;
    private static final int ACTION_CONNECT_LOGIN = 24;
    private static final int ACTION_CONNECT_BALANCE = 25;
    private static final int ACTION_CONNECT_GATE = 26;
    private static final int ACTION_CONNECT = 27;
    private static final int ACTION_RUN_ASYNC = 28;
    private static final int ACTION_SET_CONNECTED = 29;

    /** 跨线程入口统一投递具名命令到 robot 全局 actor。 */
    private void submitAction(int action, Object... args) {
        // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：Netty/会话/启动线程 → robot 全局 actor
        stateChannel.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new RobotClientCommand(this, action, args));
    }

    /** 命令体分派：仅由 robot 全局 actor 线程执行，SHALL NOT 经命令通道绕行。 */
    void executeInOwnerThread(int action, Object[] args) {
        if (action == ACTION_ON_CHANNEL_ACTIVE) {
            onChannelActiveInOwnerThread((ChannelHandlerContext) args[0]);
        } else if (action == ACTION_ON_CHANNEL_READ) {
            onChannelReadInOwnerThread((Integer) args[0], (byte[]) args[1]);
        } else if (action == ACTION_ON_CHANNEL_INACTIVE) {
            onChannelInactiveInOwnerThread((ChannelHandlerContext) args[0]);
        } else if (action == ACTION_ON_CHANNEL_EXCEPTION) {
            onChannelExceptionInOwnerThread((ChannelHandlerContext) args[0], (Throwable) args[1]);
        } else if (action == ACTION_ON_CONNECT_COMPLETE) {
            onConnectCompleteInOwnerThread((ChannelFuture) args[0], (String) args[1], (Integer) args[2],
                castBooleanFuture(args[3]));
        } else if (action == ACTION_ON_SESSION_STARTED) {
            onSessionStartedInOwnerThread((Long) args[0]);
        } else if (action == ACTION_ON_HEARTBEAT_RECEIVED) {
            onHeartbeatReceivedInOwnerThread();
        } else if (action == ACTION_ON_USER_BASE_INFO) {
            onUserBaseInfoInOwnerThread((GSToGC.UserBaseInfo) args[0]);
        } else if (action == ACTION_UPDATE_HERO_LIST) {
            updateHeroListInOwnerThread(castIntegerList(args[0]));
        } else if (action == ACTION_ON_BATTLE_BASE_INFO) {
            onBattleBaseInfoInOwnerThread((GSToGC.BattleBaseInfo) args[0]);
        } else if (action == ACTION_ON_BATTLE_SEAT_INFO) {
            onBattleSeatInfoInOwnerThread((GSToGC.BattleSeatPosInfo) args[0]);
        } else if (action == ACTION_ON_GO_APPEAR) {
            onGoAppearInOwnerThread((GSToGC.GOAppear) args[0]);
        } else if (action == ACTION_ON_BATTLE_STATE_CHANGED) {
            onBattleStateChangedInOwnerThread((GSToGC.BattleStateChange) args[0]);
        } else if (action == ACTION_ON_TRY_CHOOSE_HERO) {
            onTryChooseHeroInOwnerThread((GSToGC.TryToChooseHero) args[0]);
        } else if (action == ACTION_ON_HERO_INFO) {
            onHeroInfoInOwnerThread((GSToGC.HeroInfo) args[0]);
        } else if (action == ACTION_ON_BATTLE_FINISHED) {
            onBattleFinishedInOwnerThread((GSToGC.BattleFinish) args[0]);
        } else if (action == ACTION_ON_HP_CHANGED) {
            onHpChangedInOwnerThread((GSToGC.HPChange) args[0]);
        } else if (action == ACTION_ON_MP_CHANGED) {
            onMpChangedInOwnerThread((GSToGC.MpChange) args[0]);
        } else if (action == ACTION_HANDLE_ASK_RET) {
            handleAskRetInOwnerThread((GSToGC.AskRet) args[0]);
        } else if (action == ACTION_START_HEARTBEAT) {
            startHeartbeatInOwnerThread();
        } else if (action == ACTION_STOP_HEARTBEAT) {
            stopHeartbeatInOwnerThread();
        } else if (action == ACTION_DISCONNECT) {
            disconnectInOwnerThread();
        } else if (action == ACTION_SHUTDOWN) {
            shutdownInOwnerThread();
        } else if (action == ACTION_CONNECT_LOGIN) {
            connectToLoginServerInOwnerThread((String) args[0], (Integer) args[1], castBooleanFuture(args[2]));
        } else if (action == ACTION_CONNECT_BALANCE) {
            connectToBalanceServerInOwnerThread((String) args[0], (Integer) args[1], castBooleanFuture(args[2]));
        } else if (action == ACTION_CONNECT_GATE) {
            connectToGateServerInOwnerThread((String) args[0], (Integer) args[1], (String) args[2],
                castBooleanFuture(args[3]));
        } else if (action == ACTION_CONNECT) {
            connectInOwnerThread((String) args[0], (Integer) args[1], castBooleanFuture(args[2]));
        } else if (action == ACTION_RUN_ASYNC) {
            runAsyncInOwnerThread((String) args[0]);
        } else if (action == ACTION_SET_CONNECTED) {
            setConnectedInOwnerThread((Boolean) args[0]);
        }
    }

    @SuppressWarnings("unchecked")
    private static CompletableFuture<Boolean> castBooleanFuture(Object value) {
        return (CompletableFuture<Boolean>) value;
    }

    @SuppressWarnings("unchecked")
    private static List<Integer> castIntegerList(Object value) {
        return (List<Integer>) value;
    }

    /** 异步流程入口：按任务名注册 tick 驱动任务，SHALL NOT 保留 sleep 循环。 */
    void runAsyncInOwnerThread(String taskName) {
        if ("matchmaking".equals(taskName)) {
            tickSink.registerPeriodicTask(300L, new MatchmakingFlowTickTask(this));
        } else if ("battle-prep".equals(taskName)) {
            tickSink.registerPeriodicTask(50L, new BattlePrepFlowTickTask(this));
        } else if ("battle-scene".equals(taskName)) {
            tickSink.registerPeriodicTask(500L, new BattleSceneFlowTickTask(this));
        }
    }

    void matchmakingStepZeroInOwnerThread() {
        if (!userInfoCompleted) {
            sendCompleteUserInfo();
        }
    }

    void matchmakingStepOneInOwnerThread() {
        sendCreateMatchTeamRequest();
    }

    void matchmakingStepTwoInOwnerThread() {
        sendStartMatchRequest();
    }

    void battleSceneStepZeroInOwnerThread() {
        sendMoveCommand();
    }

    void battleSceneStepOneInOwnerThread() {
        sendUseSkillCommand();
    }

    void battlePrepStartInOwnerThread() {
        sendEnterBattleRequest();
    }

    boolean battlePrepAckedInOwnerThread() {
        return enterBattleAcked;
    }

    void battlePrepRetryInOwnerThread() {
        LOGGER.warn("Robot {} enter battle ack timeout ({}ms). Will retry EnterBattle once before trySelect.",
            robotId, 5000);
        sendEnterBattleRequest();
    }

    void battlePrepGiveUpInOwnerThread() {
        LOGGER.warn("Robot {} enter battle still not acked. Skip try/select hero to avoid false timeouts.", robotId);
    }

    boolean battlePrepTrySelectReadyInOwnerThread() {
        if (stateMachine.getBattleSubState() == BattleSubState.ASK_TRY_TO_SELECT_HERO_OK) {
            return true;
        }
        if (stateMachine.getBattleSubState() == BattleSubState.NONE) {
            sendTrySelectHero();
        }
        return false;
    }

    void battlePrepSelectHeroInOwnerThread() {
        sendSelectHero();
    }

    void battlePrepSelectTimeoutInOwnerThread() {
        LOGGER.warn("Robot {} skip select hero due to try select failed or timeout, subState: {}", robotId,
            stateMachine.getBattleSubState());
    }

    void heartbeatTickInOwnerThread() {
        if (!running || !connected) {
            return;
        }
        try {
            sendHeartbeat();
        } catch (Exception e) {
            LOGGER.error("Robot {} heartbeat error", robotId, e);
        }
    }

    // ---------- 跨线程薄入口：只投递具名命令，SHALL NOT 就地读写状态 ----------
    public void onChannelActive(ChannelHandlerContext ctx) {
        ctx.channel().attr(CLIENT_KEY).set(this);
        submitAction(ACTION_ON_CHANNEL_ACTIVE, ctx);
    }

    public void onChannelInactive(ChannelHandlerContext ctx) {
        submitAction(ACTION_ON_CHANNEL_INACTIVE, ctx);
    }

    public void onChannelException(ChannelHandlerContext ctx, Throwable cause) {
        submitAction(ACTION_ON_CHANNEL_EXCEPTION, ctx, cause);
    }

    public void onConnectComplete(ChannelFuture channelFuture, String host, int port,
        CompletableFuture<Boolean> future) {
        submitAction(ACTION_ON_CONNECT_COMPLETE, channelFuture, host, port, future);
    }

    public void onSessionStarted(long newSessionId) {
        submitAction(ACTION_ON_SESSION_STARTED, newSessionId);
    }

    public void onHeartbeatReceived() {
        submitAction(ACTION_ON_HEARTBEAT_RECEIVED);
    }

    public void onUserBaseInfo(GSToGC.UserBaseInfo userInfo) {
        submitAction(ACTION_ON_USER_BASE_INFO, userInfo);
    }

    public void updateHeroList(List<Integer> heroIds) {
        submitAction(ACTION_UPDATE_HERO_LIST, heroIds);
    }

    public void onBattleBaseInfo(GSToGC.BattleBaseInfo info) {
        submitAction(ACTION_ON_BATTLE_BASE_INFO, info);
    }

    public void onBattleSeatInfo(GSToGC.BattleSeatPosInfo seatInfo) {
        submitAction(ACTION_ON_BATTLE_SEAT_INFO, seatInfo);
    }

    public void onGoAppear(GSToGC.GOAppear appear) {
        submitAction(ACTION_ON_GO_APPEAR, appear);
    }

    public void onBattleStateChanged(GSToGC.BattleStateChange stateChange) {
        submitAction(ACTION_ON_BATTLE_STATE_CHANGED, stateChange);
    }

    public void onTryChooseHero(GSToGC.TryToChooseHero chooseHero) {
        submitAction(ACTION_ON_TRY_CHOOSE_HERO, chooseHero);
    }

    public void onHeroInfo(GSToGC.HeroInfo info) {
        submitAction(ACTION_ON_HERO_INFO, info);
    }

    public void onBattleFinished(GSToGC.BattleFinish finish) {
        submitAction(ACTION_ON_BATTLE_FINISHED, finish);
    }

    public void onHpChanged(GSToGC.HPChange change) {
        submitAction(ACTION_ON_HP_CHANGED, change);
    }

    public void onMpChanged(GSToGC.MpChange change) {
        submitAction(ACTION_ON_MP_CHANGED, change);
    }

    public void handleAskRet(GSToGC.AskRet askRet) {
        submitAction(ACTION_HANDLE_ASK_RET, askRet);
    }

    public void startHeartbeat() {
        submitAction(ACTION_START_HEARTBEAT);
    }

    public void stopHeartbeat() {
        submitAction(ACTION_STOP_HEARTBEAT);
    }

    public void disconnect() {
        submitAction(ACTION_DISCONNECT);
    }

    public void shutdown() {
        submitAction(ACTION_SHUTDOWN);
    }

    public void setConnected(boolean isConnected) {
        submitAction(ACTION_SET_CONNECTED, isConnected);
    }

    public CompletableFuture<Boolean> connectToLoginServer() {
        return connectToLoginServer(config.getLoginServerHost(), config.getLoginServerPort());
    }

    public CompletableFuture<Boolean> connectToLoginServer(String host, int port) {
        CompletableFuture<Boolean> future = new CompletableFuture<>();
        submitAction(ACTION_CONNECT_LOGIN, host, port, future);
        return future;
    }

    public CompletableFuture<Boolean> connectToBalanceServer(String host, int port) {
        CompletableFuture<Boolean> future = new CompletableFuture<>();
        submitAction(ACTION_CONNECT_BALANCE, host, port, future);
        return future;
    }

    public CompletableFuture<Boolean> connectToGateServer(String host, int port, String token) {
        CompletableFuture<Boolean> future = new CompletableFuture<>();
        submitAction(ACTION_CONNECT_GATE, host, port, token, future);
        return future;
    }

    public CompletableFuture<Boolean> connect(String host, int port) {
        CompletableFuture<Boolean> future = new CompletableFuture<>();
        submitAction(ACTION_CONNECT, host, port, future);
        return future;
    }

    public CompletableFuture<Boolean> connect() {
        return connectToLoginServer();
    }
}
