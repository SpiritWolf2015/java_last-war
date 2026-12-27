package com.gzc.just.play.last.war.centralserver.battle;

import java.util.List;
import javax.inject.Inject;
import javax.inject.Singleton;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.centralserver.battle.model.Battle;
import com.gzc.just.play.last.war.centralserver.config.cs.DevUnlockCfgManager;
import com.gzc.just.play.last.war.centralserver.config.cs.GuideAwardCfg;
import com.gzc.just.play.last.war.centralserver.config.cs.GuideAwardCfgManager;
import com.gzc.just.play.last.war.centralserver.connection.CentralServerConnector;
import com.gzc.just.play.last.war.centralserver.hero.UserHero;
import com.gzc.just.play.last.war.centralserver.hero.UserHeroRepository;
import com.gzc.just.play.last.war.centralserver.service.GuideProgressConsts;
import com.gzc.just.play.last.war.centralserver.service.UserStatusService;
import com.gzc.just.play.last.war.centralserver.user.guide.GuideStepDao;
import com.gzc.just.play.last.war.centralserver.user.model.User;
import com.gzc.just.play.last.war.common.connection.ConnectionServerType;
import com.gzc.just.play.last.war.common.connection.SendResultLogCallback;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.protobuf.cs.cstogs.CSToGS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;

/**
 * 引导战专属结算（移植 C++ {@code CCSGuideBattle::CaculateResult}，
 * {@code CentralServer/CSBattleMgr/CSGuideBattle.cpp:34-115}）。
 *
 * <p>注释原文「战斗结束，给予奖励，不需要结算界面。并且直接跳转到购买英雄商城」：
   SHALL NOT 走 {@link BattleSettlementService} 的战绩 / 成就 / 任务 / 首胜分发。
 * 奖励配置来自 {@code CS_Award.xml}，客户端下发经既有 {@code CSToGS.OrderPostToGC}(24581)。
 * {@code GuideAward} 消息与 {@code bFlag} SHALL 在循环外声明、跨玩家累积（原件行为）。</p>
 */
@Singleton
public class GuideBattleSettlementService implements ProcessService {

    /** 由图构造的默认实例。 */
    @Inject
    public GuideBattleSettlementService() {
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(GuideBattleSettlementService.class);

    private GuideAwardCfgManager guideAwardCfgManager;

    private GuideStepDao guideStepDao;

    private UserStatusService userStatusService;

    private UserHeroRepository userHeroRepository;

    private CentralServerConnector centralServerConnector;

    private DevUnlockCfgManager devUnlockCfgManager;

    /**
     * 由启动壳显式注入全部进程级业务依赖。
     *
     * @param guideAwardCfgManager 引导奖励配置
     * @param guideStepDao 教学进度仓储
     * @param userStatusService 用户状态服务
     * @param userHeroRepository 玩家英雄仓储
     * @param centralServerConnector 中心服连接器（CS→GS 下发通道）
     * @param devUnlockCfgManager 开发解锁开关配置
     */
    public void configure(GuideAwardCfgManager guideAwardCfgManager, GuideStepDao guideStepDao,
        UserStatusService userStatusService, UserHeroRepository userHeroRepository,
        CentralServerConnector centralServerConnector, DevUnlockCfgManager devUnlockCfgManager) {
        this.guideAwardCfgManager = guideAwardCfgManager;
        this.guideStepDao = guideStepDao;
        this.userStatusService = userStatusService;
        this.userHeroRepository = userHeroRepository;
        this.centralServerConnector = centralServerConnector;
        this.devUnlockCfgManager = devUnlockCfgManager;
    }

    /**
     * 结算一场引导战（SHALL 只在全局 actor 命令链内调用）。
     *
     * @param battle 战斗快照
     * @param finishBattle Scene 上报的战斗结果（C++ 原件未消费该参数）
     * @return 结算人数
     */
    public int settleGuideBattle(Battle battle, SSToCS.FinishBattle finishBattle) {
        if (battle == null) {
            return 0;
        }
        GuideAwardCfg award = guideAwardCfgManager.getGuideAwardInfo(battle.getMapId());
        GSToGC.GuideAward.Builder aw = GSToGC.GuideAward.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_GuideAward);
        boolean hasDisplayAward = false;
        int settledUsers = 0;
        for (Long userId : battle.getPlayers()) {
            if (userId == null || userId <= 0) {
                continue;
            }
            User user = userStatusService.getUserInfoObject(userId);
            if (user == null) {
                LOGGER.warn("[GUIDE_AWARD] User {} not found while settling battle {}", userId,
                    battle.getBattleId());
                continue;
            }
            if (hasGuideTask(userId, award.getTaskId())) {
                LOGGER.info("[GUIDE_AWARD] taskId {} already exists or guide ended, skip user {}",
                    award.getTaskId(), userId);
                continue;
            }
            Integer nsid = userStatusService.resolveNsidByUserId(userId);

            if (award.getGold() > 0) {
                user.addGold(award.getGold());
                aw.addAwardlist(awardEntry(GSToGC.GuideAward.dtype.type_gold, award.getGold()));
                hasDisplayAward = true;
            }
            if (award.getDiamond() > 0) {
                user.addGems(award.getDiamond());
                aw.addAwardlist(awardEntry(GSToGC.GuideAward.dtype.type_diamond, award.getDiamond()));
                hasDisplayAward = true;
            }
            if (award.getExp() > 0) {
                user.addExp(award.getExp());
            }
            if (award.getHeroid() > 0) {
                addPermanentHero(userId, award.getHeroid());
                aw.addAwardlist(awardEntry(GSToGC.GuideAward.dtype.type_goodsid, award.getHeroid()));
                hasDisplayAward = true;
            }

            if (award.getTaskId() > 0) {
                if (!guideStepDao.appendTask(userId, award.getTaskId(), false)) {
                    continue;
                }
                sendGuideStepInfo(userId, nsid);
            }
            guideStepDao.flushChanged(userId);
            userStatusService.updateUserInfo(user);
            settledUsers++;

            if (hasDisplayAward) {
                sendToGate(nsid, GSToGC.MsgID.eMsgToGCFromGS_GuideAward_VALUE, aw.build());
            }
        }
        return settledUsers;
    }

    private boolean hasGuideTask(long userId, int taskId) {
        if (guideStepDao.isGuideEnd(userId)) {
            return true;
        }
        return taskId > 0 && guideStepDao.completedTaskIds(userId).contains(taskId);
    }

    private void addPermanentHero(long userId, int heroId) {
        UserHero hero = new UserHero(null, userId, heroId, UserHero.PERSIST_TIME_ALWAYS,
            System.currentTimeMillis() / 1000);
        userHeroRepository.save(hero);
    }

    private void sendGuideStepInfo(long userId, Integer nsid) {
        GSToGC.GuideCSStepInfo.Builder builder = GSToGC.GuideCSStepInfo.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_GuideResp);
        if (devUnlockCfgManager.isSkipGuide() || guideStepDao.isGuideEnd(userId)) {
            builder.setAllcomp(true);
        } else {
            builder.setAllcomp(false);
            List<Integer> taskIds = guideStepDao.completedTaskIds(userId);
            for (Integer taskId : taskIds) {
                builder.addTaskid(taskId);
            }
        }
        sendToGate(nsid, GuideProgressConsts.MSG_ID_GUIDE_RESP, builder.build());
    }

    private GSToGC.GuideAward.awardtype awardEntry(GSToGC.GuideAward.dtype type, int value) {
        return GSToGC.GuideAward.awardtype.newBuilder().setDt(type).setIdxn(value).build();
    }

    /** 统一经 CSToGS.OrderPostToGC(24581) 把 GS→GC 消息交给 Gate 转发。 */
    private void sendToGate(Integer nsid, int otherMsgId,
        com.google.protobuf.MessageLite message) {
        if (nsid == null) {
            LOGGER.warn("[GUIDE_AWARD] Skip downlink because nsid is null, otherMsgId={}", otherMsgId);
            return;
        }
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
            centralServerConnector.getConnectionManager().trySendMsg(
                ConnectionServerType.GATE_SERVER, GuideProgressConsts.MSG_ID_ORDER_POST_TO_GC, order,
                new SendResultLogCallback(LOGGER, null,
                    "[GUIDE_AWARD] Failed to send client message, otherMsgId={}, nsid={}",
                    otherMsgId, nsid));
        } catch (Exception e) {
            LOGGER.error("[GUIDE_AWARD] Failed to send client message, otherMsgId={}, nsid={}",
                otherMsgId, nsid, e);
        }
    }
}
