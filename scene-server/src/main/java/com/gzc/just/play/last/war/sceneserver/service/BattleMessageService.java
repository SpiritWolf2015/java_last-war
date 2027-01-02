package com.gzc.just.play.last.war.sceneserver.service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import javax.inject.Inject;
import javax.inject.Named;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.connection.ConnectionServerType;
import com.gzc.just.play.last.war.common.connection.SendResultLogCallback;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;
import com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoAccess;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryAccess;
import com.gzc.just.play.last.war.sceneserver.config.BattlePhaseDurationConfig;
import com.gzc.just.play.last.war.sceneserver.config.SceneConnectionManagerConfig;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.process.CreateBattleCommand;
import com.gzc.just.play.last.war.sceneserver.process.CreateBattleSink;
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleInfoQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleUserInfoQueryDao;

/**
 * 战斗消息处理服务
 * 负责处理战斗相关的消息，如创建战斗、加入战斗、离开战斗等
 */
public class BattleMessageService implements ProcessService, CreateBattleSink {

    /** 战斗内值对象构造能力，由编译期图注入。 */
    private final BattleValueFactoryAccess battleValueFactoryAccess;

    /** 战斗中用户信息别名与兜底写入能力，由编译期图注入。 */
    private final BattleUserInfoAccess battleUserInfoAccess;

    /** 战斗信息状态与派生计算能力，由编译期图注入。 */
    private final BattleInfoAccess battleInfoAccess;

    /** 战斗类型协议转换服务，由编译期图注入。 */
    private final BattleTypeService battleTypeService;

    private final ProcessBattleInfoQueryDao processBattleInfoQueryDao;

    private final ProcessBattleUserInfoQueryDao processBattleUserInfoQueryDao;

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleMessageService.class);

    EnhancedBattleSessionManager enhancedBattleSessionManager;

    GateServerManager gateServerManager;

    BattlePhaseDurationConfig battlePhaseDurations;

    @Named(SceneConnectionManagerConfig.BEAN_NAME)
    ServerConnectionManager serverConnectionManager;

    /** 兼容历史测试：单测直接 new 本类后通过反射注入依赖。 */
    public BattleMessageService() {
        this.battleValueFactoryAccess = null;

        this.battleInfoAccess = null;
        this.battleUserInfoAccess = null;
        this.battleTypeService = null;
        this.processBattleInfoQueryDao = null;
        this.processBattleUserInfoQueryDao = null;
    }

    /** 由编译期子图经 {@code @BindsInstance} 绑定的运行期依赖构造注入。 */
    @Inject
    public BattleMessageService(EnhancedBattleSessionManager enhancedBattleSessionManager,
        GateServerManager gateServerManager,
        BattlePhaseDurationConfig battlePhaseDurations,
        ServerConnectionManager serverConnectionManager,
        ProcessBattleUserInfoQueryDao processBattleUserInfoQueryDao,
        ProcessBattleInfoQueryDao processBattleInfoQueryDao, BattleTypeService battleTypeService,
        BattleInfoAccess battleInfoAccess, BattleUserInfoAccess battleUserInfoAccess,
        BattleValueFactoryAccess battleValueFactoryAccess) {
        this.battleValueFactoryAccess = battleValueFactoryAccess;

        this.battleUserInfoAccess = battleUserInfoAccess;

        this.battleInfoAccess = battleInfoAccess;

        this.battleTypeService = battleTypeService;
        this.enhancedBattleSessionManager = enhancedBattleSessionManager;
        this.gateServerManager = gateServerManager;
        this.battlePhaseDurations = battlePhaseDurations;
        this.serverConnectionManager = serverConnectionManager;
        this.processBattleInfoQueryDao = processBattleInfoQueryDao;
        this.processBattleUserInfoQueryDao = processBattleUserInfoQueryDao;
    }

    /**
     * 处理创建战斗消息：只做命令投递，实际装配 SHALL 在进程全局 actor 线程执行。
     */
    public boolean handleCreateBattle(ChannelHandlerContext ctx, Long userId, int messageId, byte[] messageData) {
        return enhancedBattleSessionManager.submitGlobalCommand(
            new CreateBattleCommand(this, ctx, userId, messageId, messageData));
    }

    /**
     * 在进程全局 actor 线程内执行 CreateBattle 装配链。
     */
    @Override
    public boolean handleCreateBattleInOwnerThread(ChannelHandlerContext ctx, Long userId, int messageId,
        byte[] messageData) {
        try {
            CSToSS.CreateBattle createBattle = CSToSS.CreateBattle.parseFrom(messageData);

            long battleId = createBattle.hasBattleid() ? createBattle.getBattleid() : -1;
            if (battleId <= 0) {
                LOGGER.error("CreateBattle missing battleId");
                sendCreateBattleResponse(ctx, -1, false, "Invalid battleId");
                return false;
            }

            int mapId = createBattle.hasMapid() ? createBattle.getMapid() : 0;
            SceneBattleType battleType = mapBattleType(createBattle.getBattletype());
            int declaredPlayers = createBattle.getUserinfoCount() + createBattle.getAiRobotListCount();
            int maxPlayers = Math.max(declaredPlayers, 10);

            // 对齐 C++ CSSBattleMgr::OnMsgFromCS_CreateBattle（SSBattleMgr_CSMsg.cpp:37-41）：
            // battleId 已存在时记 warning 并早退：不重装配、不加玩家、不下发 CreateBattleResponse。
            BattleInfo existingBattle = enhancedBattleSessionManager.getBattleInfo(battleId);
            if (existingBattle != null) {
                LOGGER.warn("CreateBattle ignored, battle already exists: battleId={}, mapId={}, type={}",
                    battleId,
                    mapId,
                    battleType);
                return true;
            }
            // 按下发的 battleId 创建战斗
            BattleInfo battle =
                enhancedBattleSessionManager.createBattleWithId(battleId, battleType, mapId, maxPlayers);
            long now = System.currentTimeMillis();
            battleInfoAccess.setStatus(battle, BattleState.SELECTING_HERO);
            battleInfoAccess.setStateStartTime(battle, now);
            long selectHeroMillis = battlePhaseDurations.getSelectHeroMillis();
            processBattleInfoQueryDao.updateSelectHeroDeadline(battle, now + selectHeroMillis);
            // 符文 deadline 是「选英雄 + 选符文」的叠加，两档时长都来自同一份配置
            processBattleInfoQueryDao.updateSelectRuneDeadline(battle,
                now + selectHeroMillis + battlePhaseDurations.getSelectRuneMillis());
            battleInfoAccess.setLoadingDeadline(battle, null);
            processBattleInfoQueryDao.updateStartTime(battle, now);

            // 填充玩家/AI；BattleBaseInfo 延后到 owner 线程启动后再下发，避免回包在启动前被 inbox 拒收
            List<CSToSS.CreateBattle.CreateBattleUserInfo> pendingBaseInfo = new ArrayList<>();
            for (CSToSS.CreateBattle.CreateBattleUserInfo u : createBattle.getUserinfoList()) {
                BattleUserInfo bu = battleValueFactoryAccess.battleUserInfo();
                processBattleUserInfoQueryDao.updateBattleId(bu, processBattleInfoQueryDao.queryBattleId(battle));
                // 移植 C++ SSBattleMgr_CSMsg.cpp:97 AddCanUseHeroID
                processBattleUserInfoQueryDao.queryCanUseHeroList(bu).addAll(u.getCanUseHeroListList());

                // 对齐 C++：battle 内的 userId 语义必须是稳定 guid
                long guid = u.hasGuid() ? u.getGuid() : -1L;
                if (guid <= 0) {
                    // 机器人/占位：尽量给一个可重复的负ID，避免和真实 guid 冲突
                    int seat = u.hasSeat() ? u.getSeat() : 0;
                    guid = -((battleId * 100) + seat + 1);
                }
                processBattleUserInfoQueryDao.updateUserId(bu, guid);

                // 建立/刷新 guid -> (gsid,gcnid) 映射（后续所有回推必须依赖它）。
                // AI / 占位玩家没有客户端连接，usernetinfo 字段存在但值为 0，SHALL NOT 登记：
                // 否则 updateUserNetInfo 会为每个 AI 打一条 invalid args WARN，且无意义的
                // (gsid,0) 反向索引会污染 netinfo -> guid 解析。
                if (u.hasGuid() && u.hasUsernetinfo() && u.getUsernetinfo().hasN32GSID()
                    && u.getUsernetinfo().hasN32GCNSID()
                    && u.getUsernetinfo().getN32GSID() > 0
                    && u.getUsernetinfo().getN32GCNSID() > 0) {
                    enhancedBattleSessionManager.updateUserNetInfo(
                        u.getGuid(),
                        u.getUsernetinfo().getN32GSID(),
                        u.getUsernetinfo().getN32GCNSID());
                }

                processBattleUserInfoQueryDao.updateNickname(bu, u.hasNickName() ? u.getNickName() : "");

                processBattleUserInfoQueryDao.updateTeamId(bu, u.hasGrpID() ? u.getGrpID() : null);
                battleUserInfoAccess.setPosition(bu, u.hasSeat() ? u.getSeat() : null);
                battleUserInfoAccess.setIsObserver(bu, u.hasIfOB() && u.getIfOB());
                battleUserInfoAccess.setIsGM(bu, u.hasIfGM() && u.getIfGM());
                battleUserInfoAccess.setIsAI(bu, u.hasIfAiRobot() && u.getIfAiRobot());

                // AI 的英雄 SHALL 由选英雄阶段按 C++ CheckSelectHeroTimeout 广播试选/最终选定，
                // 建战时直接标记已选会让客户端看不到 AI 选英雄；AI 无客户端加载过程，直接视为已加载。
                if (Boolean.TRUE.equals(battleUserInfoAccess.getIsAI(bu))) {
                    processBattleUserInfoQueryDao.updateLoadComplete(bu, true);
                }
                // 对齐 C++：旁观者不参与选人/加载流程，但需要能进入战斗并接收同步。
                if (Boolean.TRUE.equals(battleUserInfoAccess.getIsObserver(bu))) {
                    processBattleUserInfoQueryDao.updateHeroChoosed(bu, true);
                    processBattleUserInfoQueryDao.updateLoadComplete(bu, true);
                }

                boolean added =
                    enhancedBattleSessionManager.addPlayerToBattle(processBattleInfoQueryDao.queryBattleId(battle), bu);

                if (!added) {
                    LOGGER.warn("Failed to add user {} to battle {}", processBattleUserInfoQueryDao.queryUserId(bu),
                        processBattleInfoQueryDao.queryBattleId(battle));
                }

                // 非 AI 的 BattleBaseInfo 延后下发
                if (!(u.hasIfAiRobot() && u.getIfAiRobot())) {
                    pendingBaseInfo.add(u);
                }
            }

            // 全部战斗状态写入完成后才启动 owner 线程，靠 Thread.start() 发布边保证可见性
            enhancedBattleSessionManager.startBattle(processBattleInfoQueryDao.queryBattleId(battle));
            for (CSToSS.CreateBattle.CreateBattleUserInfo u : pendingBaseInfo) {
                sendBattleBaseInfo(u, processBattleInfoQueryDao.queryBattleId(battle), mapId);
            }

            sendCreateBattleResponse(ctx, processBattleInfoQueryDao.queryBattleId(battle), true,
                "Battle created successfully");
            LOGGER.info("Created battle {} (mapId={}, type={}, players={})",
                processBattleInfoQueryDao.queryBattleId(battle), mapId, battleType,
                declaredPlayers);
            return true;
        } catch (Exception e) {
            LOGGER.error("Error handling create battle message for user: " + userId, e);
            sendCreateBattleResponse(ctx, -1, false, "Error creating battle");
            return false;
        }
    }

    // 发送响应消息
    private void sendCreateBattleResponse(ChannelHandlerContext ctx, long battleId, boolean success, String message) {
        try {
            var rsp = SSToCS.CreateBattleResponse.newBuilder()
                .setMgsid(
                    SSToCS.MsgID.eMsgToCSFromSS_CreateBattleResponse)
                .setBattleid(battleId)
                .setRst(success)
                .build();
            LOGGER.info("CreateBattleResponse,battleId={},success={},message={}", battleId, success, message);

            // 注意：8300 是 SS->CS 协议（SSToCS.CreateBattleResponse），不应该发到 Gate。
            // all-in-one 下我们通过 Scene->Central 的 server-to-server 连接直接发送给 Central。
            if (serverConnectionManager != null) {
                serverConnectionManager.trySendMsg(
                    ConnectionServerType.CENTRAL_SERVER,
                    SSToCS.MsgID.eMsgToCSFromSS_CreateBattleResponse_VALUE,
                    rsp,
                    new SendResultLogCallback(LOGGER, null,
                        "CreateBattleResponse not sent to CentralServer (not connected yet?): battleId={}, success={}",
                        battleId, success));
            }
        } catch (Exception e) {
            LOGGER.error("Failed to send CreateBattleResponse: battleId={}, success={}, msg={} ", battleId, success,
                message, e);
        }
    }

    private SceneBattleType mapBattleType(CSToSS.CreateBattle.BattleType type) {
        if (type == null) {
            return SceneBattleType.FREE; // 默认自由战斗
        }
        // 协议枚举值与 Java 枚举值完全一致，直接映射
        return battleTypeService.fromProto(type.getNumber());
    }

    private void sendBattleBaseInfo(CSToSS.CreateBattle.CreateBattleUserInfo userInfo, long battleId, Integer mapId) {
        if (userInfo == null || !userInfo.hasUsernetinfo()) {
            return;
        }
        var netInfo = userInfo.getUsernetinfo();
        int gsId = netInfo.hasN32GSID() ? netInfo.getN32GSID() : -1;
        int gcNsId = netInfo.hasN32GCNSID() ? netInfo.getN32GCNSID() : -1;
        if (gcNsId < 0) {
            LOGGER.warn("Missing GCNSID for user guid={} while sending BattleBaseInfo", userInfo.getGuid());
            return;
        }

        var gsInfo = gsId >= 0 ? gateServerManager.getGateServer(gsId) : null;
        boolean useBroadcast = (gsInfo == null || gsInfo.getChannel() == null);
        if (useBroadcast) {
            LOGGER.warn("GateServer channel not found for gsId={} when sending BattleBaseInfo, fallback to broadcast",
                gsId);
        }

        GSToGC.BattleBaseInfo baseInfo = GSToGC.BattleBaseInfo.newBuilder()

            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleBaseInfo)
            .setBattleid(battleId)
            .setIfReconnect(false)
            .setMapid(mapId == null ? 0 : mapId)
            .build();

        String msgStr = new String(baseInfo.toByteArray(), StandardCharsets.ISO_8859_1);

        SSToGS.OrderPostToGC.UserNetInfo toGc = SSToGS.OrderPostToGC.UserNetInfo.newBuilder()
            .setGsid(gsId)
            .setGcnid(gcNsId)
            .build();

        SSToGS.OrderPostToGC order = SSToGS.OrderPostToGC.newBuilder()
            .setMsgid(SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC)
            .addUsernetinfo(toGc)
            .setOthermsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleBaseInfo_VALUE)
            .setOthermsg(msgStr)
            .build();

        if (useBroadcast) {
            // 无明确GS，广播给所有 Gate，依赖 GC nsid 路由
            gateServerManager.broadcastToAllGS(order.toByteArray(), SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC_VALUE);
        } else {
            NetUtils.sendMsg(gsInfo.getChannel(), SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC_VALUE, order);
        }
    }
}
