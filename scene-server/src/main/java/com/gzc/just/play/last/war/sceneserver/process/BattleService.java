package com.gzc.just.play.last.war.sceneserver.process;

import java.util.ArrayList;
import java.util.List;
import javax.inject.Inject;
import javax.inject.Named;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.connection.ConnectionServerType;
import com.gzc.just.play.last.war.common.connection.SendResultLogCallback;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleHeroTypeAssignAccess;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleHeroTypeAssigner;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleServiceConsts;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleServiceFinishSink;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleUserInfoPositionComparator;
import com.gzc.just.play.last.war.sceneserver.battle.system.AiHeroSelectTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoAccess;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMathService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoAccess;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroServiceAccess;
import com.gzc.just.play.last.war.sceneserver.battle.system.UserNetInfoService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePhaseContextAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryAccess;
import com.gzc.just.play.last.war.sceneserver.config.BattlePhaseDurationConfig;
import com.gzc.just.play.last.war.sceneserver.config.HeroBirthConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.HeroBornPos;
import com.gzc.just.play.last.war.sceneserver.config.SceneConnectionManagerConfig;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfig;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleInfoQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleStateQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleUserInfoQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessHeroQueryDao;

/**
 * 战斗业务服务层
 * 重构版本：使用EnhancedBattleSessionManager管理战斗会话
 * 处理战斗相关的业务逻辑
 */
public class BattleService implements ProcessService, BattlePhaseTickSink, BattleServiceAccess {

    /** 英雄贫血化业务能力，由编译期图注入。 */
    private final HeroServiceAccess heroServiceAccess;

    /** 战斗内值对象构造能力，由编译期图注入。 */
    private final BattleValueFactoryAccess battleValueFactoryAccess;

    /** 战斗中用户信息别名与兜底写入能力，由编译期图注入。 */
    private final BattleUserInfoAccess battleUserInfoAccess;

    /** 战斗信息状态与派生计算能力，由编译期图注入。 */
    private final BattleInfoAccess battleInfoAccess;

    /** 纯函数服务 / dao，由编译期图注入。 */
    private final BattleMathService battleMathService;

    /** Hero pojo 的 dao 具名查询入口，由编译期图注入。 */
    private final ProcessHeroQueryDao processHeroQueryDao;

    private final ProcessBattleInfoQueryDao processBattleInfoQueryDao;

    private final ProcessBattleUserInfoQueryDao processBattleUserInfoQueryDao;

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleService.class);

    /**
     * 战前阶段（选英雄 / 选符文 / 加载）时长，默认值与 C++ 一致（60 / 10 / 10 秒）。
     *
     * 由装配入口显式注入；单测直接 new 本类时 SHALL 由调用方显式注入，
     * SHALL NOT 依赖字段初始化兜底。
     */
    BattlePhaseDurationConfig battlePhaseDurations;

    /**
     * 英雄出生点配置（对齐 C++ {@code CSSCfgMgr::getHeroBornCfg}）。
     *
     * 由装配入口显式注入（构造阶段完成 load()）；单测直接 new 本类时
     * SHALL 由调用方显式构造后注入。
     */
    HeroBirthConfigManager heroBirthConfig;

    /**
     * 战斗内英雄差异化分配：真人自选优先，未指定英雄的座位从机器人英雄池随机取，保证 6 个英雄互不相同。
     *
     * 未装配时（单测直接 new 本类）保持原有「未指定则 10001」的兜底语义。
     */
    private BattleHeroTypeAssignAccess heroTypeAssigner;

    /** 单位配置（英雄战斗属性，用于取复活时长 n32ReliveSecond）。 */
    private UnitConfigManager unitConfig;

    /** AI 选英雄阶段驱动（对齐 C++ CSSBattle::CheckSelectHeroTimeout）。 */
    private AiHeroSelectTickSystem aiHeroSelectSystem;

    /**
     * 战斗结束规则判定（对齐 C++ CSSBattle::CheckBattleFinish / CheckPlayTimeout）。
     *
     * C++ 普通战场的结束条件只有三类：推掉基地 / 全员离线超保护窗 / GM·客户端主动结束，
     * 既没有全灭即结束，也没有打满固定时长结束。
     */
    EnhancedBattleSessionManager enhancedBattleSessionManager;

    com.gzc.just.play.last.war.sceneserver.gs.GateServerManager gateServerManager;

    private final ProcessBattleStateQueryDao processBattleStateQueryDao;

    /** 用户网络信息有效性判定服务，由编译期图注入。 */
    private final UserNetInfoService userNetInfoService;

    @Named(SceneConnectionManagerConfig.BEAN_NAME)
    private ServerConnectionManager serverConnectionManager;

    /** 兼容历史测试：单测直接 new 本类后通过反射注入依赖。 */
    public BattleService() {
        this.heroServiceAccess = null;

        this.battleValueFactoryAccess = null;

        this.battleMathService = null;
        this.processHeroQueryDao = null;
        this.processBattleInfoQueryDao = null;
        this.processBattleUserInfoQueryDao = null;
        this.processBattleStateQueryDao = null;
        this.userNetInfoService = null;
        this.battleInfoAccess = null;
        this.battleUserInfoAccess = null;
    }

    /** 由编译期子图经 {@code @BindsInstance} 绑定的运行期依赖构造注入。 */
    @Inject
    public BattleService(BattlePhaseDurationConfig battlePhaseDurations,
        HeroBirthConfigManager heroBirthConfig,
        EnhancedBattleSessionManager enhancedBattleSessionManager,
        com.gzc.just.play.last.war.sceneserver.gs.GateServerManager gateServerManager,
        BattleHeroTypeAssignAccess heroTypeAssigner,
        UnitConfigManager unitConfig,
        ProcessBattleUserInfoQueryDao processBattleUserInfoQueryDao,
        ProcessBattleInfoQueryDao processBattleInfoQueryDao,
        ProcessBattleStateQueryDao processBattleStateQueryDao, ProcessHeroQueryDao processHeroQueryDao,
        BattleMathService battleMathService, UserNetInfoService userNetInfoService,
        BattleInfoAccess battleInfoAccess, BattleUserInfoAccess battleUserInfoAccess,
        BattleValueFactoryAccess battleValueFactoryAccess, HeroServiceAccess heroServiceAccess) {
        this.heroServiceAccess = heroServiceAccess;

        this.battleValueFactoryAccess = battleValueFactoryAccess;

        this.battleUserInfoAccess = battleUserInfoAccess;

        this.battleInfoAccess = battleInfoAccess;

        this.userNetInfoService = userNetInfoService;
        this.battleMathService = battleMathService;
        this.processHeroQueryDao = processHeroQueryDao;
        this.battlePhaseDurations = battlePhaseDurations;
        this.heroBirthConfig = heroBirthConfig;
        this.enhancedBattleSessionManager = enhancedBattleSessionManager;
        this.gateServerManager = gateServerManager;
        this.heroTypeAssigner = heroTypeAssigner;
        this.unitConfig = unitConfig;
        this.aiHeroSelectSystem = new AiHeroSelectTickSystem(this, unitConfig, battleInfoAccess, battleUserInfoAccess);
        this.processBattleInfoQueryDao = processBattleInfoQueryDao;
        this.processBattleUserInfoQueryDao = processBattleUserInfoQueryDao;
        this.processBattleStateQueryDao = processBattleStateQueryDao;
    }

    /**
     * 玩家加入战斗
     */
    public boolean joinBattle(Long battleId, Long userId, String nickname, Long characterId) {
        BattleInfo battle = enhancedBattleSessionManager.getBattleInfo(battleId);
        if (battle == null) {
            LOGGER.warn("Battle not found: battleId={}", battleId);
            return false;
        }
        if (userId == null || userId <= 0) {
            LOGGER.warn("Invalid player join battle params: battleId={}, userId={}", battleId, userId);
            return false;
        }

        BattleUserInfo existing = processBattleInfoQueryDao.queryPlayerInfos(battle).get(userId);
        if (existing != null) {
            if (nickname != null) {
                processBattleUserInfoQueryDao.updateNickname(existing, nickname);
            }
            if (characterId != null) {
                battleUserInfoAccess.setCharacterId(existing, characterId);
            }
            if (processBattleUserInfoQueryDao.queryJoinTime(existing) <= 0) {
                processBattleUserInfoQueryDao.updateJoinTime(existing, System.currentTimeMillis());
            }
            processBattleUserInfoQueryDao.updateOffline(existing, false);
            processBattleUserInfoQueryDao.updateReconnected(existing, false);
            processBattleUserInfoQueryDao.updateOfflineTime(existing, null);
            return true;
        }

        if (battleInfoAccess.isFull(battle)) {
            LOGGER.warn("Battle is full: battleId={}", battleId);
            return false;
        }

        BattleState status = battleInfoAccess.getStatus(battle);
        // WAITING 状态已删除，用 SELECTING_HERO 替代（对齐 C++ eSSBS_SelectHero）
        if (status != BattleState.SELECTING_HERO) {
            LOGGER.warn("Invalid battle status, cannot join: battleId={}, status={}", battleId, status);
            return false;
        }

        // 对齐 AskEnterBattle：WAITING 可在入场时切到 SELECTING_HERO，补位玩家仍允许在选人阶段入场。
        BattleUserInfo userInfo = battleValueFactoryAccess.battleUserInfo();
        processBattleUserInfoQueryDao.updateBattleId(userInfo, battleId);
        processBattleUserInfoQueryDao.updateUserId(userInfo, userId);
        processBattleUserInfoQueryDao.updateNickname(userInfo, nickname);
        battleUserInfoAccess.setCharacterId(userInfo, characterId);
        processBattleUserInfoQueryDao.updateJoinTime(userInfo, System.currentTimeMillis());
        processBattleUserInfoQueryDao.updateOffline(userInfo, false);
        processBattleUserInfoQueryDao.updateReconnected(userInfo, false);
        processBattleUserInfoQueryDao.updateOfflineTime(userInfo, null);

        boolean success = enhancedBattleSessionManager.addPlayerToBattle(battleId, userInfo);

        if (success) {
            LOGGER.info("Player joined battle session: userId={}, battleId={}, status={}", userId, battleId, status);
        } else {
            LOGGER.warn("Failed to join battle: userId={}, battleId={}", userId, battleId);
        }

        return success;
    }

    /**
     * 查询进入战斗所需的战斗信息；战斗不存在时返回 null，不创建占位战斗。
     */
    public BattleInfo findBattleForEnter(Long battleId, Long userId) {
        BattleInfo existing = enhancedBattleSessionManager.getBattleInfo(battleId);
        if (existing != null) {
            return existing;
        }
        // 对齐 C++ CSSBattleMgr::OnMsgFromGC_AskEnterBattle（SSBattleMgr_GCMsg.cpp:51-57）：
        // 战斗不存在时判定为无效战斗 ID（eEC_InvalidBattleID），SHALL NOT 就地创建占位战斗。
        LOGGER.warn("EnterBattle rejected, battle missing: battleId={}, userId={}", battleId, userId);
        return null;
    }

    /**
     * 获取战斗信息
     */
    public BattleInfo getBattleInfo(Long battleId) {
        return enhancedBattleSessionManager.getBattleInfo(battleId);
    }

    /**
     * 获取玩家所在的战斗信息
     */
    public BattleInfo getUserBattle(Long userId) {
        return enhancedBattleSessionManager.getUserBattleInfo(userId);
    }

    /**
     * 处理玩家断开连接
     */
    public void handlePlayerDisconnection(Long userId,
        BattlePhaseContextAccess context) {
        if (userId == null || userId <= 0) {
            return;
        }

        enhancedBattleSessionManager.submitGlobalCommand(
            new ClearUserNetInfoCommand(enhancedBattleSessionManager, null, userId));

        BattleInfo battle = enhancedBattleSessionManager.getUserBattleInfo(userId);
        if (battle == null) {
            return;
        }

        BattleUserInfo userInfo = processBattleInfoQueryDao.queryPlayerInfos(battle).get(userId);
        if (userInfo == null) {
            return;
        }

        long now = System.currentTimeMillis();
        processBattleUserInfoQueryDao.updateOffline(userInfo, true);
        processBattleUserInfoQueryDao.updateReconnected(userInfo, false);
        processBattleUserInfoQueryDao.updateOfflineTime(userInfo, now);

        if (context != null) {
            context.notifyPlayerDisconnected(userId);
        }

        LOGGER.info(
            "Player disconnected, marked offline in battle and cleaned up watcher subscriptions: userId={}, battleId={}, status={}",
            userId, processBattleInfoQueryDao.queryBattleId(battle), battleInfoAccess.getStatus(battle));

    }

    /**
     * 玩家尝试选择英雄 (广播给其他人但不锁定)
     */
    public boolean trySelectHero(Long userId, int heroId,
        BattlePhaseContextAccess context) {
        BattleUserInfo userInfo = getPlayerBattleStats(userId);
        if (userInfo == null) {
            LOGGER.warn("[BATTLE_FLOW] trySelectHero failed: userInfo is null for userId={} heroId={}", userId, heroId);
            return false;
        }

        BattleInfo battle = getUserBattle(userId);
        if (battle == null) {
            LOGGER.warn("[BATTLE_FLOW] trySelectHero failed: battle is null for userId={} heroId={}", userId, heroId);
            return false;
        }

        if (!canSelectHero(battle, userInfo, heroId, true)) {
            LOGGER.warn(
                "[BATTLE_FLOW] trySelectHero rejected: battleId={}, status={}, userId={}, heroId={}, heroChoosed={}, currentHero={}",
                processBattleInfoQueryDao.queryBattleId(battle), battleInfoAccess.getStatus(battle), userId, heroId,
                battleUserInfoAccess.getHeroChoosed(userInfo),
                processBattleUserInfoQueryDao.queryCharacterTypeId(userInfo));
            return false;
        }

        processBattleUserInfoQueryDao.updateCharacterTypeId(userInfo, heroId);

        if (LOGGER.isDebugEnabled()) {
            LOGGER.debug("[BATTLE_FLOW] trySelectHero ok: battleId={}, userId={}, pos={}, heroId={}",
                processBattleInfoQueryDao.queryBattleId(battle), userId,
                processBattleUserInfoQueryDao.queryPosition(userInfo), heroId);
        }

        // 广播 TryToChooseHero 消息给所有战斗参与者
        com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.TryToChooseHero.Builder builder =
            com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.TryToChooseHero.newBuilder();
        builder
            .setMsgid(com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyTryToChooseHero);
        builder.setPos(processBattleUserInfoQueryDao.queryPosition(userInfo));
        builder.setHeroid(heroId);

        com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.TryToChooseHero msg = builder.build();
        broadcastToBattle(battle, msg,
            com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyTryToChooseHero_VALUE);

        // 单独通知 OB 观众（对齐 C++ BroadMsgToGC_TrySelectHero -> SendMsgToOB）
        if (context != null) {
            context.sendMsgToOB(msg,
                com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyTryToChooseHero_VALUE);
        }

        return true;
    }

    /**
     * 玩家确认选择英雄 (锁定)
     */
    public boolean selectHero(Long userId, int heroId) {
        BattleUserInfo userInfo = getPlayerBattleStats(userId);
        if (userInfo == null) {
            LOGGER.warn("selectHero failed: userInfo is null for userId={}", userId);
            return false;
        }

        BattleInfo battle = getUserBattle(userId);
        if (battle == null) {
            LOGGER.warn("selectHero failed: battle is null for userId={}", userId);
            return false;
        }

        if (!canSelectHero(battle, userInfo, heroId, false)) {
            if (LOGGER.isDebugEnabled()) {
                LOGGER.debug("selectHero rejected: userId={} heroId={} status={}", userId, heroId,
                    battleInfoAccess.getStatus(battle));
            }
            return false;
        }

        processBattleUserInfoQueryDao.updateCharacterTypeId(userInfo, heroId);
        processBattleUserInfoQueryDao.updateHeroChoosed(userInfo, true);

        // 广播 HeroInfo (NotifyBattleHeroInfo) 消息
        com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HeroInfo.Builder builder =
            com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HeroInfo.newBuilder();
        builder
            .setMsgid(com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleHeroInfo);

        com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HeroPosInfo.Builder posBuilder =
            com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HeroPosInfo.newBuilder();
        posBuilder.setPos(processBattleUserInfoQueryDao.queryPosition(userInfo));
        posBuilder.setHeroid(heroId);

        builder.setHeroposinfo(posBuilder);

        broadcastToBattle(battle, builder.build(),
            com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleHeroInfo_VALUE);

        // 如果所有玩家均已锁定英雄，进入“选符文”阶段（对齐 C++ 状态机：SelectHero -> SelectRune -> Loading）。
        boolean allChosen = true;
        for (BattleUserInfo u : processBattleInfoQueryDao.queryPlayerInfos(battle).values()) {
            if (!Boolean.TRUE.equals(battleUserInfoAccess.getHeroChoosed(u))) {
                allChosen = false;
                break;
            }
        }

        if (allChosen && battleInfoAccess.getStatus(battle) == BattleState.SELECTING_HERO) {
            long now = System.currentTimeMillis();
            battleInfoAccess.setStatus(battle, BattleState.SELECTING_RUNE);
            battleInfoAccess.setStateStartTime(battle, now);
            processBattleInfoQueryDao.updateSelectRuneDeadline(battle,
                now + battlePhaseDurations.getSelectRuneMillis());
            broadcastBattleStateChange(battle, BattleState.SELECTING_RUNE,
                calcTimeLeftSeconds(processBattleInfoQueryDao.querySelectRuneDeadline(battle), now));
        } else {
            // 这里经常出现：某个玩家还没选完 or 并发状态已推进（例如 deadline 推进），属于正常竞态，避免刷 WARN
            if (LOGGER.isDebugEnabled()) {
                LOGGER.debug("Not all players chosen or wrong status: allChosen={}, status={}", allChosen,
                    battleInfoAccess.getStatus(battle));
            }
        }

        return true;
    }

    private boolean canSelectHero(BattleInfo battle, BattleUserInfo userInfo, int heroId, boolean checkChange) {

        // 仅在选人阶段允许
        if (battleInfoAccess.getStatus(battle) != BattleState.SELECTING_HERO) {
            // robot/all-in-one 场景下可能出现迟到包（例如 deadline 已推进到 LOADING），不视为异常
            if (LOGGER.isDebugEnabled()) {
                LOGGER.debug("Cannot select hero: battle {} is in status {}, expected SELECTING_HERO",
                    processBattleInfoQueryDao.queryBattleId(battle), battleInfoAccess.getStatus(battle));
            }
            return false;
        }

        if (Boolean.TRUE.equals(battleUserInfoAccess.getHeroChoosed(userInfo))) {
            LOGGER.warn("Cannot select hero: player {} already confirmed selection",
                processBattleUserInfoQueryDao.queryUserId(userInfo));
            return false;
        }

        if (heroId <= 0) {
            LOGGER.warn("Cannot select hero: invalid heroId {}", heroId);
            return false;
        }

        // 允许同队重复英雄，避免因随机重复导致状态阻塞
        // 即使请求相同的英雄，也应允许通过（幂等性），以便触发广播回包
        if (checkChange && processBattleUserInfoQueryDao.queryCharacterTypeId(userInfo) != null
            && processBattleUserInfoQueryDao.queryCharacterTypeId(userInfo) == heroId) {
            LOGGER.info("Player {} try select same hero {}, proceed to broadcast",
                processBattleUserInfoQueryDao.queryUserId(userInfo), heroId);
            return true;
        }

        return true;
    }

    /**
     * 单场战斗的阶段推进，SHALL 只由该战斗 owner 线程的 100ms 心跳节拍调用。
     *
     * <p>对齐 C++ CSSBattle::OnHeartBeat 在 actor 线程内完成状态切换与下发，
     * SHALL NOT 由进程级调度线程遍历全部战斗后代为写入。
     *
     * @param battle 本场战斗信息
     * @param now    当前时间戳（毫秒）
     * @param context 本场战斗阶段上下文
     */
    public void advanceBattlePhase(BattleInfo battle, long now, BattlePhaseContextAccess context) {
        if (battle == null) {
            return;
        }
        BattleState battleStatus = battleInfoAccess.getStatus(battle);
        if (battleStatus == BattleState.SELECTING_HERO) {
            handleSelectHeroPhase(battle, now, context);
        } else if (battleStatus == BattleState.SELECTING_RUNE) {
            handleSelectRunePhase(battle, now, context);
        } else if (battleStatus == BattleState.LOADING) {
            handleLoadingPhase(battle, now, context);
        } else if (battleStatus == BattleState.IN_PROGRESS) {
            handleInProgressPhase(battle, now, context);
        }
    }

    /**
     * 选符文页（对齐 GCToSS.SelectRunePage）。
     */
    public boolean selectRunePage(Long userId, int pageIndex) {
        if (userId == null || userId <= 0) {
            return false;
        }
        BattleUserInfo userInfo = getPlayerBattleStats(userId);
        if (userInfo == null) {
            return false;
        }

        BattleInfo battle = getUserBattle(userId);
        if (battle == null) {
            return false;
        }

        if (battleInfoAccess.getStatus(battle) != BattleState.SELECTING_RUNE) {
            // 迟到包：状态已推进，忽略即可
            return false;
        }

        // 旁观者不参与符文选择
        if (Boolean.TRUE.equals(battleUserInfoAccess.getIsObserver(userInfo))) {
            return true;
        }

        // 最小校验：pageIndex 允许为 0（部分客户端可能用 0 表示默认页）
        if (pageIndex < 0) {
            return false;
        }

        processBattleUserInfoQueryDao.updateRunePage(userInfo, pageIndex);

        if (LOGGER.isDebugEnabled()) {
            LOGGER.debug("[BATTLE_FLOW] selectRunePage ok: battleId={}, userId={}, runePage={}",
                processBattleInfoQueryDao.queryBattleId(battle),
                userId, pageIndex);
        }

        // 若全员已选完，允许提前推进到 Loading（对齐 C++ 收敛逻辑）
        boolean allSelected = true;
        for (BattleUserInfo u : processBattleInfoQueryDao.queryPlayerInfos(battle).values()) {
            if (u == null || Boolean.TRUE.equals(battleUserInfoAccess.getIsObserver(u))) {
                continue;
            }
            if (processBattleUserInfoQueryDao.queryRunePage(u) == null) {
                allSelected = false;
                break;
            }
        }

        if (allSelected) {
            long now = System.currentTimeMillis();
            battleInfoAccess.setStatus(battle, BattleState.LOADING);
            battleInfoAccess.setStateStartTime(battle, now);
            battleInfoAccess.setLoadingDeadline(battle, now + battlePhaseDurations.getLoadingMillis());
            broadcastBattleStateChange(battle, BattleState.LOADING,
                calcTimeLeftSeconds(processBattleInfoQueryDao.queryLoadingDeadline(battle), now));
        }

        return true;
    }

    private void handleSelectHeroPhase(BattleInfo battle, long now,
        BattlePhaseContextAccess context) {
        // 对齐 C++ CSSBattle::CheckSelectHeroTimeout：先驱动 AI 试选/最终选定，再判定全选或超时
        if (aiHeroSelectSystem != null) {
            aiHeroSelectSystem.tick(battle, now, context);
        }
        Long deadline = processBattleInfoQueryDao.querySelectHeroDeadline(battle);
        boolean allChosen = true;
        for (BattleUserInfo u : processBattleInfoQueryDao.queryPlayerInfos(battle).values()) {
            if (!Boolean.TRUE.equals(battleUserInfoAccess.getHeroChoosed(u))) {
                allChosen = false;
                break;
            }
        }
        if ((deadline != null && now >= deadline) || allChosen) {
            // 进入选符文阶段（对齐 C++）
            battleInfoAccess.setStatus(battle, BattleState.SELECTING_RUNE);
            battleInfoAccess.setStateStartTime(battle, now);
            processBattleInfoQueryDao.updateSelectRuneDeadline(battle,
                now + battlePhaseDurations.getSelectRuneMillis());
            broadcastBattleStateChange(battle, BattleState.SELECTING_RUNE,
                calcTimeLeftSeconds(processBattleInfoQueryDao.querySelectRuneDeadline(battle), now));
        }
    }

    private void handleSelectRunePhase(BattleInfo battle, long now,
        BattlePhaseContextAccess context) {
        long deadline = processBattleInfoQueryDao.querySelectRuneDeadline(battle);
        boolean timeout = deadline > 0 && now >= deadline;

        boolean allSelected = true;
        for (BattleUserInfo u : processBattleInfoQueryDao.queryPlayerInfos(battle).values()) {
            if (u == null || Boolean.TRUE.equals(battleUserInfoAccess.getIsObserver(u))) {
                continue;
            }
            if (processBattleUserInfoQueryDao.queryRunePage(u) == null) {
                allSelected = false;
                break;
            }
        }

        if (timeout || allSelected) {
            // 进入加载阶段
            battleInfoAccess.setStatus(battle, BattleState.LOADING);
            battleInfoAccess.setStateStartTime(battle, now);
            battleInfoAccess.setLoadingDeadline(battle, now + battlePhaseDurations.getLoadingMillis());
            broadcastBattleStateChange(battle, BattleState.LOADING,
                calcTimeLeftSeconds(processBattleInfoQueryDao.queryLoadingDeadline(battle), now));
        }
    }

    private void handleLoadingPhase(BattleInfo battle, long now,
        BattlePhaseContextAccess context) {
        boolean allLoaded = true;
        for (BattleUserInfo u : processBattleInfoQueryDao.queryPlayerInfos(battle).values()) {
            if (u == null || Boolean.TRUE.equals(battleUserInfoAccess.getIsObserver(u))) {
                continue;
            }
            if (!Boolean.TRUE.equals(battleUserInfoAccess.getLoadComplete(u))) {
                allLoaded = false;
                break;
            }
        }
        long loadingDeadline = processBattleInfoQueryDao.queryLoadingDeadline(battle);
        boolean timeout = loadingDeadline > 0 && now >= loadingDeadline;
        if (allLoaded || timeout) {
            enterInProgress(battle, now, allLoaded ? "allLoaded" : "timeout", context);
        }
    }

    private void handleInProgressPhase(BattleInfo battle, long now,
        BattlePhaseContextAccess context) {
        if (battle == null || processBattleInfoQueryDao.queryBattleId(battle) <= 0) {
            return;
        }

        long startTime = processBattleInfoQueryDao.queryStartTime(battle);
        if (startTime <= 0) {
            return;
        }

        // 对齐 C++ CSSBattle::CheckPlayTimeout（SSBattle.cpp:442-491）：全员离线超过保护窗则结束，
        // 胜者固定为 0。C++ 没有“全灭即结束”，也没有任何固定时长超时，因此这里不做其它判定。
        if (context == null || !context.hasFinishRules()) {
            return;
        }
        if (context.checkAllOfflineTimeout(battle, now)) {
            finishBattle(battle, now, 0, "allOffline", context);
        }
    }

    /**
     * battle 线程内 / GM 入口请求结束战斗的统一出口。
     *
     * @param winnerCamp 胜方阵营（0 表示无胜者，对齐 C++ 全员离线结束传 0）
     */
    public void finishBattleById(long battleId, int winnerCamp, String reason,
        BattlePhaseContextAccess context) {
        if (battleId <= 0) {
            return;
        }
        BattleInfo battle = enhancedBattleSessionManager.getBattleInfo(battleId);
        if (battle == null) {
            LOGGER.warn("[BATTLE_FINISH] battle not found: battleId={}, reason={}", battleId, reason);
            return;
        }
        finishBattle(battle, System.currentTimeMillis(), winnerCamp, reason, context);
    }

    private void finishBattle(BattleInfo battle, long now, int winnerCamp, String reason,
        BattlePhaseContextAccess context) {
        if (battle == null || processBattleInfoQueryDao.queryBattleId(battle) <= 0) {
            return;
        }

        // C++ 中无 CANCELLED 状态，用 FINISHED + cancelReason 区分
        if (battleInfoAccess.getStatus(battle) == BattleState.FINISHED) {
            return;
        }

        long battleId = processBattleInfoQueryDao.queryBattleId(battle);
        processBattleInfoQueryDao.updateWinnerTeamId(battle, winnerCamp);

        try {
            // 1) 广播结束状态（协议值 finish=4，与客户端 eBS_Finished 一致）
            broadcastBattleStateChange(battle, BattleState.FINISHED, 0);

            // 2) 广播 BattleFinish：bulidguid 对齐 C++ PostMsgToGC_BattleResult（SSBattle_MsgPoster.cpp:81-95）
            //    ——填败方基地的 objGUID，不是 battleId。客户端按该 GUID 查实体播基地爆炸表现
            //    （PlayState.cs:203-227），且客户端建筑实体的 GUID 恒等于配置 objIdx，
            //    因此这里要剥掉内部 GUID 的 battleId 高位。
            long loserBaseObjGuid = context != null ? context.resolveLoserBaseObjGuid(winnerCamp) : 0L;
            com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.BattleFinish finish =
                com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.BattleFinish.newBuilder()
                    .setMsgid(
                        com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleFinish)
                    .setBulidguid(loserBaseObjGuid)
                    .build();
            broadcastToBattle(battle, finish,
                com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleFinish_VALUE);

            // 3) 广播战绩 BroadcastBatteleRes（MsgId 57，对齐 C++ PostMsgToGC_BattleResultHeroInfo）
            broadcastBattleResult(battle, winnerCamp, context);

            // 4) 单独通知 OB 观众（对齐 C++ PostMsgToGC_BattleResult -> SendMsgToOB）
            if (context != null) {
                context.sendMsgToOB(finish,
                    com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleFinish_VALUE);
            }

            LOGGER.info("[BATTLE_FINISH] broadcasted: battleId={}, winnerCamp={}, bulidguid={}, reason={}",
                battleId, winnerCamp, loserBaseObjGuid, reason);

        } catch (Exception e) {
            LOGGER.error("[BATTLE_FINISH] broadcast failed: battleId={} reason={}", battleId, reason, e);
        }

        reportFinishBattleToCentral(battle, now, reason, context);

        if (context != null && context.hasFinishRules()) {
            context.resetFinishRules();
        }

        // 5) 清理 battle session/映射
        enhancedBattleSessionManager.endBattle(battleId);

        // 6) battle 对象会在 manager 内被移除；此处仅记日志
        LOGGER.info("[BATTLE_FINISH] ended: battleId={}, winnerCamp={}, reason={}, now={}",
            battleId, winnerCamp, reason, now);
    }

    /**
     * 广播战绩（对齐 C++ PostMsgToGC_BattleResultHeroInfo，SSBattle_MsgPoster.cpp:283-312）。
     *
     * <p>C++ 是在同一条消息上循环覆盖 ifwin 后逐人发送：resinfo 全员相同，ifwin 按各自阵营。
     * 这里同样逐人构造，保证每个人收到的 ifwin 是自己的。
     */
    private void broadcastBattleResult(BattleInfo battle, int winnerCamp,
        BattlePhaseContextAccess context) {
        var builder = com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.BroadcastBatteleRes.newBuilder()
            .setMsgid(com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_BroadCurBattleResult);

        for (BattleUserInfo userInfo : processBattleInfoQueryDao.queryPlayerInfos(battle).values()) {
            if (userInfo == null || Boolean.TRUE.equals(battleUserInfoAccess.getIsObserver(userInfo))) {
                continue;
            }
            var resInfo = builder.addResinfoBuilder()
                .setNickname(processBattleUserInfoQueryDao.queryNickname(userInfo) != null
                    ? processBattleUserInfoQueryDao.queryNickname(userInfo)
                    : "");
            int campId = processBattleUserInfoQueryDao.queryTeamId(userInfo) != null
                ? processBattleUserInfoQueryDao.queryTeamId(userInfo)
                : 0;
            resInfo.setCamgpid(campId);

            GameUnit unit = context != null ? context.getUnit(context.resolveHeroObjGuid(userInfo)) : null;
            if (unit instanceof Hero hero) {
                resInfo.setObjguid(processHeroQueryDao.queryObjectId(hero))
                    .setHeroid(processHeroQueryDao.queryHeroTypeId(hero))
                    .setCurlevel(Math.max(1, processHeroQueryDao.queryLevel(hero)))
                    .setKilltimes(Math.max(0, processBattleUserInfoQueryDao.queryKills(userInfo)))
                    .setDeadtimes(Math.max(0, processBattleUserInfoQueryDao.queryDeaths(userInfo)))
                    .setAsstimes(Math.max(0, processBattleUserInfoQueryDao.queryAssists(userInfo)))
                    .setTotalcp(Math.max(0, processHeroQueryDao.queryPersonalCp(hero)))
                    .setLasthit(Math.max(0, processBattleUserInfoQueryDao.queryLastHitCount(userInfo)));
            }
        }

        for (BattleUserInfo userInfo : processBattleInfoQueryDao.queryPlayerInfos(battle).values()) {
            if (userInfo == null || processBattleUserInfoQueryDao.queryUserId(userInfo) <= 0) {
                continue;
            }
            int campId = processBattleUserInfoQueryDao.queryTeamId(userInfo) != null
                ? processBattleUserInfoQueryDao.queryTeamId(userInfo)
                : 0;
            builder.setIfwin(winnerCamp > 0 && campId == winnerCamp);
            sendToSingleUser(battle, processBattleUserInfoQueryDao.queryUserId(userInfo), builder.build(),
                com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_BroadCurBattleResult_VALUE);
        }

        LOGGER.info("[BATTLE_FINISH] battle result broadcasted: battleId={}, winnerCamp={}, resinfo={}",
            processBattleInfoQueryDao.queryBattleId(battle), winnerCamp, builder.getResinfoCount());
    }

    /** 按单个用户回推消息（战绩的 ifwin 因人而异，不能走批量同一条消息）。 */
    private void sendToSingleUser(BattleInfo battle, long userId, com.google.protobuf.Message msg, int otherMsgId) {
        if (battle == null || userId <= 0) {
            return;
        }
        enhancedBattleSessionManager.submitGlobalCommand(new SendToSingleUserCommand(
            enhancedBattleSessionManager, userId, msg, otherMsgId, userNetInfoService));
    }

    private void reportFinishBattleToCentral(BattleInfo battle, long now, String reason,
        BattlePhaseContextAccess context) {
        if (battle == null || processBattleInfoQueryDao.queryBattleId(battle) <= 0) {
            return;
        }

        SSToCS.FinishBattle finishBattle = buildFinishBattleReport(battle, now, context);
        if (serverConnectionManager == null) {
            return;
        }
        int winGrpId = finishBattle.hasWinGrpID() ? finishBattle.getWinGrpID() : 0;
        int userResults = finishBattle.getBattelUserDataListCount();
        serverConnectionManager.trySendMsg(
            ConnectionServerType.CENTRAL_SERVER,
            SSToCS.MsgID.eMsgToCSFromSS_FinishBattle_VALUE,
            finishBattle,
            new SendResultLogCallback(LOGGER,
                "[BATTLE_FINISH] reported to Central: battleId={}, winGrpId={}, userResults={}, reason={}",
                "[BATTLE_FINISH] failed to report to Central: battleId={}, winGrpId={}, userResults={}, reason={}",
                processBattleInfoQueryDao.queryBattleId(battle), winGrpId, userResults, reason));
    }

    private SSToCS.FinishBattle buildFinishBattleReport(BattleInfo battle, long now,
        BattlePhaseContextAccess context) {
        SSToCS.FinishBattle.Builder builder = SSToCS.FinishBattle.newBuilder()
            .setMgsid(SSToCS.MsgID.eMsgToCSFromSS_FinishBattle)
            .setBattleid(processBattleInfoQueryDao.queryBattleId(battle))
            .setWinGrpID(Math.max(0,
                processBattleInfoQueryDao.queryWinnerTeamId(battle) != null
                    ? processBattleInfoQueryDao.queryWinnerTeamId(battle)
                    : 0));

        long battleDurationSeconds = processBattleInfoQueryDao.queryStartTime(battle) > 0
            ? Math.max(0L, (now - processBattleInfoQueryDao.queryStartTime(battle)) / 1000L)
            : 0L;
        int safeDurationSeconds = (int) Math.min(Integer.MAX_VALUE, battleDurationSeconds);

        for (BattleUserInfo userInfo : processBattleInfoQueryDao.queryPlayerInfos(battle).values()) {
            if (userInfo == null) {
                continue;
            }
            if (processBattleUserInfoQueryDao.queryUserId(userInfo) <= 0
                || Boolean.TRUE.equals(battleUserInfoAccess.getIsObserver(userInfo))) {
                continue;
            }

            long heroObjGuid = context != null ? context.resolveHeroObjGuid(userInfo) : 0L;
            if (heroObjGuid <= 0) {
                continue;
            }

            int heroTypeId = processBattleUserInfoQueryDao.queryCharacterTypeId(userInfo) != null
                && processBattleUserInfoQueryDao.queryCharacterTypeId(userInfo) > 0
                    ? processBattleUserInfoQueryDao.queryCharacterTypeId(userInfo)
                    : Math.max(0, processBattleUserInfoQueryDao.queryCharacterId(userInfo));
            int heroLevel = 1;
            int totalCp = 0;
            long diamondUsed = 0L;
            long goldUsed = 0L;

            if (context != null) {
                GameUnit unit = context.getUnit(heroObjGuid);
                if (unit instanceof Hero hero) {
                    heroLevel = Math.max(1, processHeroQueryDao.queryLevel(hero));
                    totalCp = Math.max(0, processHeroQueryDao.queryPersonalCp(hero));
                    diamondUsed = Math.max(0L, processHeroQueryDao.queryDiamondUsed(hero));
                    goldUsed = Math.max(0L, processHeroQueryDao.queryGoldSpent(hero));
                    if (heroTypeId <= 0) {
                        heroTypeId = Math.max(0, processHeroQueryDao.queryHeroTypeId(hero));
                    }
                }
            }

            builder.addBattelUserDataList(SSToCS.FinishBattle.BattleUserData.newBuilder()
                .setGuid(processBattleUserInfoQueryDao.queryUserId(userInfo))
                .setHeroguid(heroObjGuid)
                .setTimeinsecond(safeDurationSeconds)
                .setIfEnd(true)
                .setHeroid(Math.max(0, heroTypeId))
                .setRunepage(Math.max(0,
                    processBattleUserInfoQueryDao.queryRunePage(userInfo) != null
                        ? processBattleUserInfoQueryDao.queryRunePage(userInfo)
                        : 0))
                .setDeadtimes(Math.max(0, processBattleUserInfoQueryDao.queryDeaths(userInfo)))
                .setHerokills(Math.max(0, processBattleUserInfoQueryDao.queryKills(userInfo)))
                .setDestorybuilding(Math.max(0, processBattleUserInfoQueryDao.queryDestroyBuildingCount(userInfo)))
                .setDiamondused(diamondUsed)
                .setGoldused(goldUsed)
                .setLasthitnum(Math.max(0, processBattleUserInfoQueryDao.queryLastHitCount(userInfo)))
                .setAsskillnum(Math.max(0, processBattleUserInfoQueryDao.queryAssists(userInfo)))

                .setHerolv(Math.max(1, heroLevel))
                .setTotalcp(Math.max(0, totalCp))
                .setIfAiRobot(Boolean.TRUE.equals(battleUserInfoAccess.getIsAI(userInfo)))
                .build());
        }
        return builder.build();
    }

    /**
     * 进入 IN_PROGRESS 的统一入口（收敛心跳推进与事件推进），保证：
     * - 状态切换与广播
     * - 一次性 bootstrap（生成与入场）
     * - 启动 BattleSession tick
     */
    private void enterInProgress(BattleInfo battle, long now, String reason,
        BattlePhaseContextAccess context) {
        if (battle == null) {
            return;
        }

        // 幂等保护：避免重复广播，但允许补齐 bootstrap / 启动 tick
        if (battleInfoAccess.getStatus(battle) == BattleState.IN_PROGRESS) {
            bootstrapBattleWorldIfNeeded(battle, "reenter:" + reason, context);

            if (context != null) {
                context.startBattle();
            }
            return;
        }

        battleInfoAccess.setStatus(battle, BattleState.IN_PROGRESS);
        processBattleInfoQueryDao.updateStartTime(battle, now);

        // 对齐 C++ CSSBattle::CheckLoadingTimeOut（SSBattle.cpp:428-438）：循环内先逐座位
        // OnAppearInSight 下发英雄 GOAppear，最后才 SetBattleState(eSSBS_Playing) 广播状态。
        // 顺序颠倒时客户端先收到 eBS_Playing 关掉 loading 遮罩、摇杆可拖，但本地玩家
        // GOAppear 还在 bootstrap 里没发，VirtualStickUI.SendMove 会因
        // PlayerManager.Instance.LocalPlayer 为 null 抛 NullReferenceException。
        long bootstrapBegin = System.currentTimeMillis();
        bootstrapBattleWorldIfNeeded(battle, reason, context);
        LOGGER.info("[BATTLE_BOOTSTRAP] enterInProgress bootstrap cost: battleId={}, costMs={}",
            processBattleInfoQueryDao.queryBattleId(battle), System.currentTimeMillis() - bootstrapBegin);
        broadcastBattleStateChange(battle, BattleState.IN_PROGRESS, 0);

        // 关键：业务状态进入 IN_PROGRESS 后，同步启动 BattleSession 的战斗循环（否则不会 tick）。
        if (context != null) {
            context.startBattle();
        } else {
            LOGGER.warn("[BATTLE_FLOW] BattleSession missing when starting battle: battleId={}",
                processBattleInfoQueryDao.queryBattleId(battle));
        }
    }

    /**
     * 对齐 C++ CSSBattle::CheckLoadingTimeOut 的“一次性生成与入场”。
     *
     * 当前阶段目标：先做到客户端可见（GOAppear + 基础 HP/MP/heroInfo），后续阶段再补齐地图刷怪/AI/同步。
     */
    private void bootstrapBattleWorldIfNeeded(BattleInfo battle, String reason,
        BattlePhaseContextAccess context) {
        if (battle == null) {
            return;
        }
        if (processBattleInfoQueryDao.queryInProgressInitialized(battle)) {
            return;
        }

        // 先置位，保证并发路径幂等（即使后续失败也避免重复刷屏；需要重试可手工重置）
        processBattleInfoQueryDao.updateInProgressInitialized(battle, true);

        try {
            long battleId = processBattleInfoQueryDao.queryBattleId(battle);
            if (battleId <= 0) {
                LOGGER.warn("[BATTLE_BOOTSTRAP] skip: invalid battleId, reason={}", reason);
                return;
            }

            // 注册结束出口：battle 线程内判定出结束条件（如基地被摧毁）后回调本服务执行结束
            if (context != null) {
                context.bindBattleFinishSink(new BattleServiceFinishSink(this, context));
            }

            // 对齐 C++ LoadMapConfigNpc（SSBattle.cpp:324 / SSBattle_Scene.cpp:21-33）：
            // 全员 loadComplete 后按 MapObjCfg 创建静态建筑（基地 / 箭塔 / 祭坛 / 商店），
            // 先于英雄入场。registerUnit 内部有 battle 线程门禁，这里无需额外投递命令。
            if (context != null) {
                context.loadMapConfigNpc();
            }

            // 1) GOAppear（对象出现）
            var appearBuilder = com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.GOAppear.newBuilder()
                .setMsgid(
                    com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear);

            // 2) HP/MP 信息
            var hpBuilder = com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.NotifyHPInfo.newBuilder()
                .setMsgid(com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyHPInfo);
            var mpBuilder = com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.NotifyMPInfo.newBuilder()
                .setMsgid(com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyMPInfo);

            java.util.List<com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.NotifyHeroInfo> heroInfos =
                new java.util.ArrayList<>();

            int mapId = processBattleInfoQueryDao.queryMapId(battle);
            // 对齐 C++：m_asBattleUserInfo 是数组，下标 i 即座位顺序；Java 侧是 HashMap，
            // 迭代顺序不确定会让「第 i 个英雄落在哪个方位」每次都不一样，这里按座位号固定下来。
            List<BattleUserInfo> sortedUsers =
                new ArrayList<>(processBattleInfoQueryDao.queryPlayerInfos(battle).values());
            var sortedUserIterator = sortedUsers.iterator();
            while (sortedUserIterator.hasNext()) {
                if (sortedUserIterator.next() == null) {
                    sortedUserIterator.remove();
                }
            }
            sortedUsers.sort(new BattleUserInfoPositionComparator());

            // 英雄差异化分配：真人自选优先，未指定英雄的座位从机器人英雄池随机取（同一 seed 结果可复现）
            int[] assignedHeroTypeIds = heroTypeAssigner != null
                ? heroTypeAssigner.assign(context != null ? context.getRandomSeed() : battleId,
                    sortedUsers, processBattleInfoQueryDao.queryMapId(battle))
                : null;

            // 对齐 C++：m_asBattleUserInfo[i].un32HeroTypeID 是出场与重连共用的同一字段
            // （SSBattle_MsgPoster.cpp:235）。自动分配结果 SHALL 回写，避免重连 heroid 恒为 0。
            applyAssignedHeroTypeIds(sortedUsers, assignedHeroTypeIds);

            int idx = 0;
            for (BattleUserInfo u : sortedUsers) {
                int heroIndex = idx++;
                long playerGuid = processBattleUserInfoQueryDao.queryUserId(u);
                // 英雄与 NPC 共用同一个 battle 内计数器（对齐 C++ GenerateObjGUID）；
                // 计数起点 MiniBattleObjNum 保证动态段不与静态建筑的 objIdx 段相交。
                long objGuid = context.capabilityBundle().nextSummonObjGuid();

                // 对齐 C++：OB/旁观者可以进入 battle，但不一定拥有“可控英雄”。
                // Java 侧约定：OB 绑定 heroObjGuid=0，仅作为 watcher（上帝视角）。
                if (Boolean.TRUE.equals(battleUserInfoAccess.getIsObserver(u))) {
                    if (context != null) {
                        context.capabilityBundle().bindPlayerHeroObjGuid(playerGuid, 0L);
                        context.capabilityBundle().setPlayerObserver(playerGuid, true);
                    }
                    continue;
                }

                int teamId =
                    processBattleUserInfoQueryDao.queryTeamId(u) != null ? processBattleUserInfoQueryDao.queryTeamId(u)
                        : 1;
                int camp = teamId; // 先用 teamId 作为 camp（后续可对齐 C++ camp 规则）

                int heroTypeId = resolveAssignedHeroTypeId(u, assignedHeroTypeIds, heroIndex);

                // 对齐 C++ CSSBattle.cpp:356-360：泉水点 + 半径 200 的环形偏移，方位由下标决定
                int[] spawn = calcHeroSpawn(mapId, camp, heroIndex);
                int x = spawn[0];
                int y = spawn[1];
                int z = spawn[2];
                int angle = spawn[3];

                int maxHp =
                    (processBattleUserInfoQueryDao.queryMaxHealth(u) > 0)
                        ? processBattleUserInfoQueryDao.queryMaxHealth(u) : 1000;
                int curHp = (processBattleUserInfoQueryDao.queryCurrentHealth(u) > 0)
                    ? processBattleUserInfoQueryDao.queryCurrentHealth(u) : maxHp;
                int maxMp = 100;
                int curMp = 100;

                appearBuilder.addInfo(
                    com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.GOAppear.AppearInfo.newBuilder()
                        // 对齐 C++ SSBattle.cpp:375/380：masterguid 是英雄所属玩家的 userGuid，
                        // 客户端用它做 PlayerManager.AccountDic 的 key 并判定 LocalPlayer；
                        // 缺省 0 会让所有英雄归并到同一个账号且永远建不出 LocalPlayer。
                        .setMasterguid(playerGuid)
                        .setObjguid(objGuid)
                        .setCamp(camp)
                        .setPos(com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.Pos.newBuilder().setX(x).setZ(z)
                            .build())
                        .setDir(com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.Dir.newBuilder().setAngle(angle)
                            .build())
                        .setHp(curHp)
                        .setMp(curMp)
                        .setObjType(com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.ObjType.ObjType_Hero)
                        .setObjTypeId(heroTypeId)
                        .build());

                hpBuilder
                    .addHpinfo(com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.NotifyHPInfo.HPInfo.newBuilder()
                        .setGuid(objGuid)
                        .setCurhp(curHp)
                        .setMaxhp(maxHp)
                        .build());

                mpBuilder
                    .addMpinfo(com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.NotifyMPInfo.MPInfo.newBuilder()
                        .setGuid(objGuid)
                        .setCurmp(curMp)
                        .setMaxmp(maxMp)
                        .build());

                heroInfos.add(com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.NotifyHeroInfo.newBuilder()
                    .setMsgid(com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroInfo)
                    .setGuid(objGuid)
                    .setLevel(1)
                    .setExp(0)
                    .setFury(0)
                    .setAbsorb1(0)
                    .setAbsorb2(0)
                    .build());

                // 将 hero 的运行时数据同步回 battle 用户信息（供胜负判定/统计使用）
                syncHeroRuntimeStats(u, maxHp, curHp);

                // 绑定玩家对应的英雄 objguid（供后续 move/skill/tick 使用）
                if (context != null) {
                    context.capabilityBundle().bindPlayerHeroObjGuid(playerGuid, objGuid);
                    context.capabilityBundle().setPlayerObserver(playerGuid, false);
                    context.capabilityBundle().initHeroRuntime(objGuid, camp, heroTypeId, x, z, angle);

                    // 创建战斗世界里的 Hero 对象（正式开打后逻辑基于 GameUnit/伤害计算）
                    // 对齐 C++：teamId == 2 对应 CAMP_2，teamId == 1 对应 CAMP_1
                    com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp campEnum =
                        (teamId == 2)
                            ? com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp.CAMP_2
                            : com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp.CAMP_1;

                    com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero heroUnit =
                        context.capabilityBundle().getUnitFactory().createHero(
                            objGuid,
                            playerGuid,
                            heroTypeId,
                            "Hero_" + heroTypeId,
                            processBattleUserInfoQueryDao.queryNickname(u) != null
                                ? processBattleUserInfoQueryDao.queryNickname(u)
                                : ("Player_" + playerGuid),
                            campEnum,
                            maxHp,
                            maxMp,
                            context.capabilityBundle());
                    // 对齐 C++ CSSHero 构造参数 sMasterGUID（SSGameObject.cpp:24 唯一赋值点）：
                    // 英雄的 masterGuid 就是所属玩家 userGuid，SightNotifyService 的 GOAppear 直接用它
                    processHeroQueryDao.updateMasterGuid(heroUnit, playerGuid);
                    processHeroQueryDao.updatePosX(heroUnit, x);
                    processHeroQueryDao.updatePosY(heroUnit, y);
                    processHeroQueryDao.updatePosZ(heroUnit, z);
                    context.gameUnitTableAccess().updateAttack(heroUnit,
                        processBattleUserInfoQueryDao.queryAttack(u) != null
                            ? processBattleUserInfoQueryDao.queryAttack(u)
                            : 100);
                    context.gameUnitTableAccess().updateDefense(heroUnit,
                        processBattleUserInfoQueryDao.queryDefense(u) != null
                            ? processBattleUserInfoQueryDao.queryDefense(u)
                            : 20);
                    context.gameUnitWriteAccess().setSpeed(heroUnit,
                        processBattleUserInfoQueryDao.querySpeed(u) != null
                            ? processBattleUserInfoQueryDao.querySpeed(u)
                            : BattleServiceConsts.DEFAULT_HERO_MOVE_SPEED);
                    // 对齐 C++ SSGUParameterMgr.cpp:55：复活时长来自单位战斗属性 n32ReliveSecond，不硬编码。
                    heroServiceAccess.setReliveTimeMillis(heroUnit, resolveReliveTimeMillis(heroTypeId));
                    context.gameUnitWriteAccess().setAttackDist(heroUnit, resolveAttackDist(heroTypeId));
                    // 对齐 C++ CSSHero::GetHeroBornPos：入场时定下出生点，复活时按它复位。
                    heroServiceAccess.setBornPos(heroUnit, x, y, z, angle);
                    processHeroQueryDao.queryBattleSession(heroUnit).resetFuryOnEnterBattle(heroUnit);

                    if (!context.capabilityBundle().registerUnit(heroUnit)) {
                        LOGGER.error(
                            "[BATTLE_BOOTSTRAP] register hero failed (duplicate objGuid): battleId={}, objGuid={}, playerGuid={}",
                            battleId, objGuid, playerGuid);
                        continue;
                    }
                    // 对齐 C++ SSBattle.cpp:404-408：AddHero 后 ChangeCP(400*1000) 与 SyncCpToCl()。
                    // CurCP 未下发时客户端 CP 标签会保留 UI 初始文本，且购买因 personalCp=0 被拒。
                    context.gameUnitWriteAccess().setPersonalCp(heroUnit, BattleServiceConsts.DEFAULT_PERSONAL_CP);
                    context.notifyCurCp(objGuid, processHeroQueryDao.queryPersonalCp(heroUnit),
                        processHeroQueryDao.queryTeamCp(heroUnit));
                    // masterGuid 与出生点直接落日志：客户端建不出 LocalPlayer 时可一眼看出是不是它们
                    LOGGER.info(
                        "[BATTLE_BOOTSTRAP] hero: battleId={}, masterGuid={}, objGuid={}, camp={}, heroTypeId={}, pos=({},{},{}), angle={}",
                        battleId, playerGuid, objGuid, camp, heroTypeId, x, y, z, angle);
                }
            }

            broadcastToBattle(battle, appearBuilder.build(),
                com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear_VALUE);
            broadcastToBattle(battle, hpBuilder.build(),
                com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyHPInfo_VALUE);
            broadcastToBattle(battle, mpBuilder.build(),
                com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyMPInfo_VALUE);

            for (var hi : heroInfos) {
                broadcastToBattle(battle, hi,
                    com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroInfo_VALUE);
            }

            // 对齐 C++ SSBattle.cpp:410 英雄初始化循环里的 SyncBattleDelayTime(piUser)：
            // 开局下发 15 秒出门装倒计时，此时尚未 startBattle，状态未置 IN_PROGRESS。
            if (context != null) {
                context.reconnectSnapshotService().sendInitialBattleDelayTimeToAll();
            }

            // 对齐 C++ SSBattle.cpp:413-420：英雄初始化循环后逐座位 PostMsgToGC_BattleHeroInfo。
            // 客户端 BattleingData 靠 BroadcastBattleHeroInfo(55) 的 AddInitPlayer 建立条目，
            // 否则 CpDic 无 key，CPLabel 保留 UI 初始文本且战绩 UI 无数据。
            if (context != null) {
                context.reconnectSnapshotService().broadcastBattleHeroInfoSnapshot();
            }

            LOGGER.info("[BATTLE_BOOTSTRAP] done: battleId={}, reason={}, heroes={}, players={} ",
                battleId, reason, idx,
                processBattleInfoQueryDao.queryPlayerInfos(battle) != null
                    ? processBattleInfoQueryDao.queryPlayerInfos(battle).size()
                    : 0);

        } catch (Exception e) {
            LOGGER.error("[BATTLE_BOOTSTRAP] failed: battleId={} reason={} ",
                processBattleInfoQueryDao.queryBattleId(battle), reason, e);
        }
    }

    /** 同步 hero 运行时属性到 battle 用户信息（供胜负判定/统计使用）。 */
    private void syncHeroRuntimeStats(BattleUserInfo u, int maxHp, int curHp) {
        processBattleUserInfoQueryDao.updateMaxHealth(u, maxHp);
        processBattleUserInfoQueryDao.updateCurrentHealth(u, curHp);
        if (processBattleUserInfoQueryDao.queryAttack(u) == null) {
            processBattleUserInfoQueryDao.updateAttack(u, 100);
        }
        if (processBattleUserInfoQueryDao.queryDefense(u) == null) {
            processBattleUserInfoQueryDao.updateDefense(u, 20);
        }
        if (processBattleUserInfoQueryDao.querySpeed(u) == null) {
            // 对齐 C++ HeroCfg.xml 的 n32BaseMoveSpeed=720（世界单位/秒）
            processBattleUserInfoQueryDao.updateSpeed(u, BattleServiceConsts.DEFAULT_HERO_MOVE_SPEED);
        }
    }

    /**
     * 取英雄的攻击距离，对齐 C++ SSGUParameterMgr.cpp:64 把 n32AttackDist 写进 eEffectCAte_AttackDist。
     *
     * @param heroTypeId 英雄类型 ID
     * @return 攻击距离；配置缺失时为 0（判定时回退到技能配置的释放距离）
     */
    private int resolveAttackDist(int heroTypeId) {
        if (unitConfig == null) {
            return 0;
        }
        UnitConfig cfg = unitConfig.getHeroConfigByTypeId(heroTypeId);
        return cfg != null ? cfg.getBaseAttackDist() : 0;
    }

    /**
     * 取英雄的复活时长（毫秒），对齐 C++ SSGUParameterMgr.cpp:55 把 n32ReliveSecond 写进 eEffectCate_ReliveTime。
     *
     * @param heroTypeId 英雄类型 ID
     * @return 复活时长（毫秒）；配置缺失时为 0，SHALL NOT 给硬编码兜底
     */
    private long resolveReliveTimeMillis(int heroTypeId) {
        if (unitConfig == null) {
            return 0L;
        }
        UnitConfig cfg = unitConfig.getHeroConfigByTypeId(heroTypeId);
        return cfg != null ? cfg.getBaseReliveSecond() : 0L;
    }

    /**

    /**
     * 把自动分配出的 heroTypeId 回写到座位信息，使出场与重连读取同一来源。
     *
     * <p>真人自选（{@code characterTypeId > 0}）SHALL NOT 被覆盖；分配结果为 0
     * （OB 位或异常）SHALL NOT 写入。回写发生在 GOAppear 之前，保证两者同源。</p>
     *
     * @param sortedUsers         按座位顺序排列的用户信息，与分配数组下标一一对应
     * @param assignedHeroTypeIds {@link BattleHeroTypeAssigner#assign} 的返回数组，可为 null
     */
    private void applyAssignedHeroTypeIds(List<BattleUserInfo> sortedUsers, int[] assignedHeroTypeIds) {
        if (assignedHeroTypeIds == null) {
            return;
        }
        for (int i = 0; i < sortedUsers.size() && i < assignedHeroTypeIds.length; i++) {
            BattleUserInfo user = sortedUsers.get(i);
            int heroTypeId = assignedHeroTypeIds[i];
            if (user == null || heroTypeId <= 0) {
                continue;
            }
            Integer chosen = processBattleUserInfoQueryDao.queryCharacterTypeId(user);
            if (chosen != null && chosen > 0) {
                continue;
            }
            processBattleUserInfoQueryDao.updateCharacterTypeId(user, heroTypeId);
        }
    }

    /**
     * 取当前座位的 heroTypeId：优先用分配器结果，分配器未装配/未覆盖时回退原有语义。
     *
     * @param assignedHeroTypeIds {@link BattleHeroTypeAssigner#assign} 的返回数组，与 sortedUsers 下标一一对应
     * @param heroIndex           当前座位在 sortedUsers 中的下标
     */
    private int resolveAssignedHeroTypeId(BattleUserInfo u, int[] assignedHeroTypeIds, int heroIndex) {
        if (assignedHeroTypeIds != null && heroIndex < assignedHeroTypeIds.length
            && assignedHeroTypeIds[heroIndex] > 0) {
            return assignedHeroTypeIds[heroIndex];
        }
        return (processBattleUserInfoQueryDao.queryCharacterTypeId(u) != null
            && processBattleUserInfoQueryDao.queryCharacterTypeId(u) > 0)
                ? processBattleUserInfoQueryDao.queryCharacterTypeId(u)
                : 10001;
    }

    /**
     * 计算第 index 个英雄的出生点与朝向，返回 {x, y, z, angle}。
     *
     * 对齐 C++ {@code CSSBattle::CheckLoadingTimeOut} 的英雄入场（{@code SSBattle.cpp:340-375}）：
     * 出生点 = 泉水点 + {@code (cos(bornAngle), 0, sin(bornAngle)) * 200}，
     * 其中 {@code bornAngle = ((i / 2) % 3) * (2π / 3)}；朝向取配置的 {@code Orientation}，
     * 经 {@code CSSBattle::SetDir} 换算成 {@code atan2(z, x) * 10000}。
     *
     * 坐标量纲：客户端 {@code ConvertPosToVector3} 是 {@code pos / 100}，与 C++ 的地图坐标一致。
     */
    private int[] calcHeroSpawn(int mapId, int camp, int index) {
        HeroBornPos born = heroBirthConfig.getHeroBornPos(mapId, camp);
        double bornAngle = ((index / 2) % 3) * (Math.PI * 2.0 / 3.0);
        double x = born.pos().x + Math.cos(bornAngle) * BattleServiceConsts.HERO_BORN_SCATTER_RADIUS;
        double z = born.pos().z + Math.sin(bornAngle) * BattleServiceConsts.HERO_BORN_SCATTER_RADIUS;
        int angle = battleMathService.calcAngleRadTimes10000(born.dir());
        return new int[]{
            (int) Math.round(x),
            (int) Math.round(born.pos().y),
            (int) Math.round(z),
            angle
        };
    }

    /**
     * 处理玩家加载完成（事件驱动，避免仅依赖心跳）
     */
    public void markPlayerLoadComplete(Long userId, BattlePhaseContextAccess context) {
        BattleUserInfo userInfo = getPlayerBattleStats(userId);
        if (userInfo == null) {
            LOGGER.warn("Failed to handle load complete: player info not found userId={}", userId);
            return;
        }
        processBattleUserInfoQueryDao.updateLoadComplete(userInfo, true);

        BattleInfo battle = getUserBattle(userId);
        if (battle == null) {
            LOGGER.warn("Failed to handle load complete: battle not found userId={}", userId);
            return;
        }

        boolean allLoaded = true;
        for (BattleUserInfo u : processBattleInfoQueryDao.queryPlayerInfos(battle).values()) {
            if (u == null || Boolean.TRUE.equals(battleUserInfoAccess.getIsObserver(u))) {
                continue;
            }
            if (!Boolean.TRUE.equals(battleUserInfoAccess.getLoadComplete(u))) {
                allLoaded = false;
                break;
            }
        }
        if (allLoaded && battleInfoAccess.getStatus(battle) == BattleState.LOADING) {
            long now = System.currentTimeMillis();
            enterInProgress(battle, now, "loadComplete", context);
        }

    }

    /**
     * 广播战斗阶段变更。
     *
     * state SHALL 是 {@link BattleState} 而不是字面量：协议值取 {@link BattleState#getCode()}
     * （selecthero=0 / selectrune=1 / loading=2 / playing=3 / finish=4），与客户端
     * e_BattleState、C++ eSSBS_* 三方一致。历史上这里写死过 4/3/5/7，客户端 switch 无 case
     * 命中，表现为加载进度条走完后停在加载界面、不进战斗场景。
     */
    private void broadcastBattleStateChange(BattleInfo battle, BattleState state, int timeLeftSec) {
        LOGGER.info("Broadcast battle state change: battleId={}, state={}, timeLeftSec={}",
            battle != null ? processBattleInfoQueryDao.queryBattleId(battle) : "null",
            state != null ? processBattleStateQueryDao.queryCode(state) : "null", timeLeftSec);

        if (battle == null || state == null) {
            return;
        }
        var msg = com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.BattleStateChange.newBuilder()
            .setMsgid(com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleStateChange)
            .setState(processBattleStateQueryDao.queryCode(state))
            .setStatetimeleft(Math.max(0, timeLeftSec))
            .build();

        broadcastToBattle(battle, msg,
            com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleStateChange_VALUE);
    }

    /**
     * 正式开打后：广播 HPChange（对应 C++ SSGUParameterMgr::SynHP）。
     */
    public void broadcastHpChange(BattleInfo battle, long objGuid, int hp,
        com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPMPChangeReason reason) {
        if (battle == null || objGuid <= 0) {
            return;
        }
        var msg = com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPChange.newBuilder()
            .setMsgid(com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyHPChange)
            .setGuid(objGuid)
            .setHp(hp)
            .setReason(reason != null ? reason
                : com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPMPChangeReason.NormalHurt)
            .build();

        broadcastToBattle(battle, msg,
            com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyHPChange_VALUE);
    }

    public void broadcastMpChange(BattleInfo battle, long objGuid, int mp,
        com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPMPChangeReason reason) {
        if (battle == null || objGuid <= 0) {
            return;
        }
        var msg = com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MpChange.newBuilder()
            .setMsgid(com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyMPChange)
            .setGuid(objGuid)
            .setMp(mp)
            .setReason(reason != null ? reason
                : com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPMPChangeReason.SkillConsume)
            .build();

        broadcastToBattle(battle, msg,
            com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyMPChange_VALUE);
    }

    private int calcTimeLeftSeconds(Long deadline, long now) {
        if (deadline == null) {
            return 0;
        }
        long left = deadline - now;
        return (int) Math.max(0, left / 1000);
    }

    /**
     * 获取活跃战斗数量
     */
    public int getActiveBattleCount() {
        return enhancedBattleSessionManager.getActiveBattleCount();
    }

    /**
     * 获取玩家战斗统计信息
     */
    public BattleUserInfo getPlayerBattleStats(Long userId) {
        BattleInfo battle = enhancedBattleSessionManager.getUserBattleInfo(userId);
        if (battle == null) {
            return null;
        }

        // 直接按 userId 取
        return userId != null ? processBattleInfoQueryDao.queryPlayerInfos(battle).get(userId) : null;
    }

    private void broadcastToBattle(BattleInfo battle, com.google.protobuf.Message msg, int otherMsgId) {
        if (battle == null) {
            return;
        }
        enhancedBattleSessionManager.submitGlobalCommand(new BroadcastToBattleCommand(
            enhancedBattleSessionManager, battle, msg, otherMsgId, userNetInfoService));
    }
}
