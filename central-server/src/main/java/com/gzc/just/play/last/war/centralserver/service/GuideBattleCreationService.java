package com.gzc.just.play.last.war.centralserver.service;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javax.inject.Inject;
import javax.inject.Singleton;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.centralserver.battle.BattleIdGenerator;
import com.gzc.just.play.last.war.centralserver.battle.BattleManager;
import com.gzc.just.play.last.war.centralserver.battle.model.AiRobotIdentity;
import com.gzc.just.play.last.war.centralserver.config.MapLogicCfgManager;
import com.gzc.just.play.last.war.centralserver.config.SMapLogicCfg;
import com.gzc.just.play.last.war.centralserver.connection.CentralServerConnector;
import com.gzc.just.play.last.war.centralserver.connection.SceneServerRegistry;
import com.gzc.just.play.last.war.centralserver.global.DispatchCommandSink;
import com.gzc.just.play.last.war.centralserver.hero.HeroOwnershipService;
import com.gzc.just.play.last.war.centralserver.user.BattleState;
import com.gzc.just.play.last.war.centralserver.user.BattleType;
import com.gzc.just.play.last.war.centralserver.user.UserBattleInfo;
import com.gzc.just.play.last.war.centralserver.user.model.User;
import com.gzc.just.play.last.war.common.connection.ConnectionServerType;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.cs.cstogs.CSToGS;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;

/**
 * 引导战建战服务（移植 C++ {@code CCSBattleMgr::AskCreateGuideBattle} 与
 * {@code CCSBattle::Start}，{@code CentralServer/CSBattleMgr/CSUserMgr_GCGuideMsg.cpp:60-134}、
 * {@code CSBattle.cpp:123-224}）。
 *
 * <p>本服务 SHALL 只由 {@code GuideBattleCommand} 在全局 actor 单线程内调用：校验、
 * 全局唯一发号、{@code BattleManager} 写入与 {@code CreateBattle}
 * 下发全在 {@link #create(long, int, int, int, ChannelHandlerContext)} 内完成，
 * 与 C++ 「CS 主线程串行执行」同构，保证普通 {@code long} 发号器不会并发自增。</p>
 *
 * <p>校验链顺序、Guide1 / Guide2 两分支、Guide2 按 {@code PlayerModel} 补 AI 的座位规则
 * 逐项对齐 C++ 原件；失败路径回 {@code GSToGC.AskRet}(askid=8240) 且 SHALL NOT 发号。</p>
 */
@Singleton
public class GuideBattleCreationService implements ProcessService {

    /** 由图构造的默认实例。 */
    @Inject
    public GuideBattleCreationService() {
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(GuideBattleCreationService.class);

    private BattleManager battleManager;

    /** 结果动作回投到 central 全局 actor 的命令通道，由启动壳显式注入。 */
    private DispatchCommandSink commandSink;

    private BattleIdGenerator battleIdGenerator;

    private UserStatusService userStatusService;

    private MapLogicCfgManager mapLogicCfgManager;

    private AiRobotIdentityService aiRobotIdentityService;

    private SceneServerRegistry sceneServerRegistry;

    private CentralServerConnector centralServerConnector;

    private HeroOwnershipService heroOwnershipService;

    private int defaultGateServerId;

    /**
     * 由启动壳显式注入全部进程级业务依赖（A2，SHALL NOT 用容器反查）。
     *
     * @param battleManager 进程级战斗状态中心
     * @param battleIdGenerator 全局唯一 battleId 发号器
     * @param userStatusService 用户状态服务
     * @param mapLogicCfgManager 地图逻辑配置
     * @param aiRobotIdentityService AI 补位身份分配服务
     * @param sceneServerRegistry SceneServer 实例注册表
     * @param centralServerConnector 中心服连接器（无实例登记时的既有下发通道）
     * @param heroOwnershipService 玩家可选英雄服务
     * @param defaultGateServerId Gate 服 id（ServerConfig.xml 的 gate.server.id）
     */
    public void configure(BattleManager battleManager, BattleIdGenerator battleIdGenerator,
        UserStatusService userStatusService, MapLogicCfgManager mapLogicCfgManager,
        AiRobotIdentityService aiRobotIdentityService,
        SceneServerRegistry sceneServerRegistry, CentralServerConnector centralServerConnector,
        HeroOwnershipService heroOwnershipService, int defaultGateServerId) {
        this.battleManager = battleManager;
        this.battleIdGenerator = battleIdGenerator;
        this.userStatusService = userStatusService;
        this.mapLogicCfgManager = mapLogicCfgManager;
        this.aiRobotIdentityService = aiRobotIdentityService;
        this.sceneServerRegistry = sceneServerRegistry;
        this.centralServerConnector = centralServerConnector;
        this.heroOwnershipService = heroOwnershipService;
        this.defaultGateServerId = defaultGateServerId;
    }

    /** 由图入口显式注入命令通道（与 handler 注入同一处），SHALL NOT 用静态反查。 */
    public void configureCommandSink(DispatchCommandSink commandSink) {
        this.commandSink = commandSink;
    }

    /**
     * 建一场引导战（GUIDE1 或 GUIDE2），完整对齐 C++ {@code AskCreateGuideBattle}。
     *
     * <p>校验顺序：地图配置非空 → 玩家未处于战斗 → 存在可用 SceneServer →
     * 玩家战斗类型为 Free → 引导类型合法；任一失败回 {@code AskRet} 且 SHALL NOT 发号。
     * 成功后依次推进玩家状态、发号、下发 {@code CreateBattle}、登记战斗快照、
     * 回写战斗类型、登记 SS 承载计数、下发 {@code BattleSeatPosInfo} 给客户端。
     * {@code BattleBaseInfo} 由 SS 建战成功后下发，SHALL NOT 在此提前下发。</p>
     *
     * @param userId 玩家 id
     * @param nsid Gate 连接 id
     * @param mapId 地图 id
     * @param ntype 引导类型（1=First，2=Second）
     * @param gateCtx Gate 连接上下文，用于客户端下发与失败回包
     */
    public void create(long userId, int nsid, int mapId, int ntype, ChannelHandlerContext gateCtx) {
        SMapLogicCfg logicCfg = mapLogicCfgManager.getMapLogicCfg(mapId);
        if (logicCfg == null) {
            LOGGER.warn("Guide battle rejected: invalid mapId={}, nsid={}", mapId, nsid);
            sendAskRet(gateCtx, nsid, CentralMatchConsts.ERR_INVALID_MAP_ID);
            return;
        }

        User user = userStatusService.getUserInfoObject(userId);
        if (user == null || user.getBattleInfo() == null) {
            LOGGER.warn("Guide battle rejected: user {} not found, nsid={}", userId, nsid);
            sendAskRet(gateCtx, nsid, CentralMatchConsts.ERR_NULL_USER);
            return;
        }
        UserBattleInfo battleInfo = user.getBattleInfo();
        if (battleInfo.getBattleId() > 0) {
            LOGGER.warn("Guide battle rejected: user {} already in battle {}, nsid={}",
                userId, battleInfo.getBattleId(), nsid);
            sendAskRet(gateCtx, nsid, CentralMatchConsts.ERR_JUST_IN_BATTLE);
            return;
        }

        Integer ssid = sceneServerRegistry.selectLeastLoadedSsid();
        if (ssid == null) {
            LOGGER.warn("Guide battle rejected: no usable SceneServer, nsid={}", nsid);
            sendAskRet(gateCtx, nsid, CentralMatchConsts.ERR_NULL_SCENE_SERVER);
            return;
        }
        if (battleInfo.getBattleType() != BattleType.Free) {
            LOGGER.warn("Guide battle rejected: user {} battleType={} not Free, nsid={}",
                userId, battleInfo.getBattleType(), nsid);
            sendAskRet(gateCtx, nsid, CentralMatchConsts.ERR_JUST_IN_BATTLE);
            return;
        }
        if (ntype != CentralMatchConsts.GUIDE_TYPE_FIRST && ntype != CentralMatchConsts.GUIDE_TYPE_SECOND) {
            LOGGER.warn("Guide battle rejected: invalid ntype={}, nsid={}", ntype, nsid);
            sendAskRet(gateCtx, nsid, CentralMatchConsts.ERR_INVALID_GUIDE_TYPE);
            return;
        }

        boolean first = ntype == CentralMatchConsts.GUIDE_TYPE_FIRST;
        BattleType userBattleType = first ? BattleType.Guide1 : BattleType.Guide2;
        CSToSS.CreateBattle.BattleType protoBattleType = first
            ? CSToSS.CreateBattle.BattleType.eBattleType_Guide1
            : CSToSS.CreateBattle.BattleType.eBattleType_Guide2;

        // C++ CSUserMgr_GCGuideMsg.cpp:103-117：按 PlayerModel 逐阵营补 AI 座位，
        // 真人所在阵营从 totalAi=1 起（座位 1 已由真人占用）。
        Map<Integer, Integer> aiRobots = new LinkedHashMap<>();
        if (!first) {
            fillAiRobots(logicCfg.getPlayerModel(), aiRobots);
        }

        // C++ :95 / :118：先把玩家置为对应引导类型 + Wait，再进 Start() 的 Async 推进。
        battleInfo.changeTypeWithState(userBattleType, BattleState.Wait);

        // 对齐 C++ CCSBattle 构造期一次生成 m_AIRobots：座位表与建战请求取同一批中文名。
        Map<Integer, AiRobotIdentity> aiIdentities = aiRobotIdentityService.assign(aiRobots);
        // 唯一生产取号点，SHALL 只在全局 actor 可达路径（本方法经 GuideBattleCommand 进入 actor）。
        long battleId = battleIdGenerator.next();
        LOGGER.info("Guide battle create: battleId={}, mapId={}, ntype={}, userId={}, nsid={}, ssId={}, aiRobots={}",
            battleId, mapId, ntype, userId, nsid, ssid, aiRobots.size());

        // C++ CCSBattle::Start()（CSBattle.cpp:158-167）：下发之前置 Async + 写入 battleId。
        battleManager.markPlayersAsync(battleId, Collections.singletonList(userId));

        // 连接状态位于独立 owner，结果经具名命令回投本 actor 后继续（D6.4 B 类）。
        sendCreateBattleToScene(battleId, mapId, protoBattleType, userId, nsid,
            user, aiRobots, aiIdentities, ssid,
            new GuideBattleSentAction(this, battleId, mapId, userId, nsid, gateCtx, userBattleType,
                ssid, battleInfo, user, aiRobots, aiIdentities));
    }

    /** CreateBattle 下发结果回投入口，仅在 central 全局 actor 内执行。 */
    public void onGuideBattleSent(boolean sent, long battleId, int mapId, long userId, int nsid,
        ChannelHandlerContext gateCtx, BattleType userBattleType, Integer ssid,
        UserBattleInfo battleInfo, User user, Map<Integer, Integer> aiRobots,
        Map<Integer, AiRobotIdentity> aiIdentities) {
        if (!sent) {
            // 对齐 C++ CCSBattle::Abort() 的 Clear(1)：下发失败把玩家回滚空闲，
            // SHALL NOT 发 AskRet 之外的成功表现，也 SHALL NOT 登记战斗快照。
            battleInfo.clear(1);
            LOGGER.warn("Guide battle create failed: CreateBattle not sent, battleId={}, nsid={}", battleId, nsid);
            sendAskRet(gateCtx, nsid, CentralMatchConsts.ERR_NULL_SCENE_SERVER);
            return;
        }

        battleManager.registerSceneBattle(battleId, "guide-" + battleId, mapId, 1,
            Collections.singletonMap(userId, 1), ssid);
        // 对齐 C++ CCSBattle::m_Type：建战入口写入类型，供孤儿清除时做玩家状态回收。
        battleManager.setBattleType(battleId, userBattleType);
        battleManager.markPlayersAsync(battleId);
        sceneServerRegistry.addBattleNum(ssid, 1);

        // C++ CCSBattle::Start()（CSBattle.cpp:125-157）：非房间类型补发完整座位表，
        // 客户端只有在收到座位表后才会建立 LocalAccount，否则选英雄会空引用。
        // BattleBaseInfo(8) SHALL NOT 在此下发：C++ 由 SS 建战成功后发
        // （SSBattleMgr_CSMsg.cpp:268-276），Java 对应 BattleMessageService.sendBattleBaseInfo。
        if (gateCtx != null && gateCtx.channel() != null && gateCtx.channel().isActive()) {
            sendBattleSeatPosInfo(gateCtx, nsid,
                buildBattleSeatPosInfo(userId, nsid, user, aiRobots, aiIdentities));
        }
    }

    /**
     * 按 {@code PlayerModel} 补 AI 座位（逐行对齐 C++ {@code CSUserMgr_GCGuideMsg.cpp:105-116}）。
     *
     * @param playerModel 每阵营人数列表，如 3v3 为 [3, 3]
     * @param aiRobots 输出：key=座位号 {@code i + totalAi * size}，value=阵营 {@code i}
     */
    private void fillAiRobots(List<Integer> playerModel, Map<Integer, Integer> aiRobots) {
        int campCount = playerModel.size();
        int userCamp = 1;
        for (int i = 1; i <= campCount; i++) {
            int totalAi = 0;
            if (i == userCamp) {
                totalAi = 1;
            }
            int model = playerModel.get(i - 1);
            while (totalAi < model) {
                aiRobots.put(i + totalAi * campCount, i);
                totalAi++;
            }
        }
    }

    /**
     * 组 {@code CSToSS.CreateBattle} 并下发给选中的 SceneServer。
     *
     * @param onResult 下发结果动作（同 owner 线程直接调用，legacy 通道经具名命令回投）
     */
    private void sendCreateBattleToScene(long battleId, int mapId,
        CSToSS.CreateBattle.BattleType battleType, long userId, int nsid,
        User user, Map<Integer, Integer> aiRobots, Map<Integer, AiRobotIdentity> aiIdentities,
        Integer ssid, Consumer<Boolean> onResult) {
        try {
            CSToSS.CreateBattle.Builder builder = CSToSS.CreateBattle.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_CreateBattle)
                .setBattleid(battleId)
                .setMapid(mapId)
                .setBattletype(battleType);

            CSToSS.SUserNetInfo netInfo = CSToSS.SUserNetInfo.newBuilder()
                .setN32GSID(defaultGateServerId)
                .setN32GCNSID(nsid)
                .build();
            CSToSS.CreateBattle.CreateBattleUserInfo.Builder userBuilder =
                CSToSS.CreateBattle.CreateBattleUserInfo.newBuilder()
                    .setUsernetinfo(netInfo)
                    .setGuid(userId)
                    .setSeat(1)
                    .setGrpID(1)
                    .setNickName(resolvePlayerDisplayName(user, nsid))
                    .setVipLv(0)
                    .setIfAiRobot(false);
            for (int heroId : heroOwnershipService.ownedHeroIds(userId)) {
                userBuilder.addCanUseHeroList(heroId);
            }
            builder.addUserinfo(userBuilder);

            // C++ CSBattle.cpp:208-220：AI 既进 userinfo（ifAiRobot=true），也进 aiRobotList。
            for (Map.Entry<Integer, Integer> ai : aiRobots.entrySet()) {
                int seat = ai.getKey();
                int camp = ai.getValue();
                CSToSS.SUserNetInfo aiNet = CSToSS.SUserNetInfo.newBuilder()
                    .setN32GSID(defaultGateServerId)
                    .setN32GCNSID(0)
                    .build();
                builder.addUserinfo(CSToSS.CreateBattle.CreateBattleUserInfo.newBuilder()
                    .setUsernetinfo(aiNet)
                    .setGuid(CentralMatchConsts.AI_ROBOT_GUID_BASE + seat)
                    .setSeat(seat)
                    .setGrpID(camp)
                    .setNickName(aiIdentities.get(seat).getNickname())
                    .setVipLv(0)
                    .setIfAiRobot(true));
                builder.addAiRobotList(CSToSS.CreateBattle.AiRobotInfo.newBuilder()
                    .setSeat(seat)
                    .setAitype(camp));
            }

            Channel targetChannel = sceneServerRegistry.findChannel(ssid);
            if (targetChannel != null) {
                NetUtils.sendMsg(targetChannel, CSToSS.MsgId.eMsgToSSFromCS_CreateBattle_VALUE,
                    builder.build());
                LOGGER.info("Sent CreateBattle to SceneServer: battleId={}, ssId={}, seats={}",
                    battleId, ssid, 1 + aiRobots.size());
                onResult.accept(true);
                return;
            }
            // 注册表尚未登记实例时沿用既有按服务类型下发通道，结果经具名命令回投本 actor。
            centralServerConnector.getConnectionManager().trySendMsg(
                ConnectionServerType.SCENE_SERVER,
                CSToSS.MsgId.eMsgToSSFromCS_CreateBattle_VALUE,
                builder.build(),
                new CentralResultCallback(commandSink,
                    new GuideBattleSendLogAction(LOGGER, battleId, onResult)));
        } catch (Exception e) {
            LOGGER.error("Failed to send CreateBattle for guide battle: battleId={}", battleId, e);
            onResult.accept(false);
        }
    }

    /**
     * 组装战斗座位表（对齐 C++ {@code CCSBattle::Start()} 的非房间分支）。
     *
     * @return 含真人 seat=1 与全部 AI 座位的座位表
     */
    private GSToGC.BattleSeatPosInfo buildBattleSeatPosInfo(long userId, int nsid, User user,
        Map<Integer, Integer> aiRobots, Map<Integer, AiRobotIdentity> aiIdentities) {
        GSToGC.BattleSeatPosInfo.Builder seatMsg = GSToGC.BattleSeatPosInfo.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleSeatPosInfo);
        seatMsg.addPosinfo(GSToGC.BattleSeatPosInfo.PosInfo.newBuilder()
            .setPos(1)
            .setGuid(userId)
            .setNickname(resolvePlayerDisplayName(user, nsid))
            .setIfmaster(false)
            .setIfready(true)
            .setHeadid(user.getHeadId() == null ? 0 : user.getHeadId())
            .setGold(user.getGold() == null ? 0L : user.getGold()));
        for (Map.Entry<Integer, Integer> ai : aiRobots.entrySet()) {
            int seat = ai.getKey();
            seatMsg.addPosinfo(GSToGC.BattleSeatPosInfo.PosInfo.newBuilder()
                .setPos(seat)
                .setGuid(CentralMatchConsts.AI_ROBOT_GUID_BASE + seat)
                .setNickname(aiIdentities.get(seat).getNickname())
                .setIfmaster(false)
                .setIfready(true)
                .setHeadid(aiIdentities.get(seat).getHeadId())
                .setGold(0));
        }
        return seatMsg.build();
    }

    /** 下发战斗座位表给客户端（经 Gate 转发的 CSToGS.OrderPostToGC）。 */
    private void sendBattleSeatPosInfo(ChannelHandlerContext gateCtx, int nsid,
        GSToGC.BattleSeatPosInfo seatInfo) {
        sendToClient(gateCtx, nsid, GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleSeatPosInfo_VALUE, seatInfo);
    }

    /** 失败回包：GSToGC.AskRet(askid=8240)，对齐 C++ PostMsgToGC_AskRetMsg(8240, ret)。 */
    private void sendAskRet(ChannelHandlerContext gateCtx, int nsid, int errorCode) {
        if (gateCtx == null || gateCtx.channel() == null) {
            return;
        }
        sendToClient(gateCtx, nsid, GSToGC.MsgID.eMsgToGCFromGS_GCAskRet_VALUE,
            GSToGC.AskRet.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_GCAskRet)
                .setAskid(CentralMatchConsts.ASK_ID_GUIDE_BATTLE)
                .setErrorcode(errorCode)
                .build());
    }

    /** 统一经 CSToGS.OrderPostToGC(24581) 把 GS→GC 消息交给 Gate 转发。 */
    private void sendToClient(ChannelHandlerContext gateCtx, int nsid, int otherMsgId,
        com.google.protobuf.MessageLite message) {
        try {
            CSToGS.OrderPostToGC.UserNetInfo userNetInfo = CSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                .setGcnid(nsid)
                .build();
            CSToGS.OrderPostToGC order = CSToGS.OrderPostToGC.newBuilder()
                .setMsgid(CSToGS.MsgID.eMsgToGSFromCS_OrderPostToGC)
                .addUsernetinfo(userNetInfo)
                .setOthermsgid(otherMsgId)
                .setOthermsg(message.toByteString())
                .build();
            NetUtils.sendMsg(gateCtx.channel(), CentralMatchConsts.MSG_ID_ORDER_POST_TO_GC, order);
        } catch (Exception e) {
            LOGGER.error("Failed to send client message, otherMsgId={}, nsid={}", otherMsgId, nsid, e);
        }
    }

    /** 取玩家显示名（对齐 MatchmakingService.resolvePlayerDisplayName）。 */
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
}
