package com.gzc.just.play.last.war.sceneserver.battle.service;

import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 玩家状态类入站消息编排服务（service 层）。
 *
 * <p>承接选角 / 选英雄 / 符文页 / 加载完成 / 祭坛上报 / 引导步骤 / 断线 / 快速结束
 * 等消息的入口层参数校验与委托，业务逻辑仍由玩家战斗状态服务与战斗根对象承载。
 * 本服务为战斗级组件，由战斗对象图在构造时注入本场依赖，不持有跨战斗状态，
 * 不提供全局反查入口。
 */
@BattleScope
public class BattlePlayerStateMessageService implements InBattleService {

    private final BattleInfoService battleInfoService = new BattleInfoService();

    private final BattleUserInfoService battleUserInfoService = new BattleUserInfoService();

    /** 日志：记录选英雄 / 加载完成 / 快速结束等流程的异常与关键分支。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(BattlePlayerStateMessageService.class);

    /** 玩家战斗状态服务：读战斗信息、选英雄 / 符文页、断线清理与结束流程。 */
    private final BattleService battleService;

    /** 本场战斗根对象：消息经 submitCommand 收口到 owner 线程执行。 */
    private final BattleSession battleSession;

    /**
     * 由 Dagger 战斗对象图构造。
     *
     * @param battleService 玩家战斗状态服务
     * @param battleSession 本场战斗根对象
     */
    @Inject
    public BattlePlayerStateMessageService(BattleService battleService, BattleSession battleSession) {
        this.battleService = battleService;
        this.battleSession = battleSession;
    }

    /** 选角：入口层校验后投递 command 写入角色与英雄类型。 */
    public void handleSelectCharacter(Long userId, Long characterId, Integer heroTypeId) {
        if (userId == null || userId <= 0) {
            return;
        }
        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null || battle.getBattleId() <= 0) {
            return;
        }
        var session = battleSession;
        if (session == null) {
            return;
        }

        final long uid = userId;
        final Long cid = characterId;
        final Integer hid = heroTypeId;

        // 强 A 形态：只投递 command。
        session.submitCommand(new SelectCharacterCommand(this, uid, cid, hid));
    }

    /** 试选英雄：入口层校验后投递 command 委托 trySelectHero。 */
    public void handleTrySelectHero(Long userId, Integer heroId) {
        if (userId == null || userId <= 0) {
            return;
        }
        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null || battle.getBattleId() <= 0) {
            return;
        }
        var session = battleSession;
        if (session == null) {
            return;
        }

        final long uid = userId;
        final int hid = (heroId != null) ? heroId : 0;

        // 强 A 形态：只投递 command。
        session.submitCommand(new TrySelectHeroCommand(this, uid, hid));
    }

    /** 锁定英雄：入口层校验后投递 command 委托 selectHero。 */
    public void handleSelectHero(Long userId, Integer heroId) {
        if (userId == null || userId <= 0) {
            return;
        }
        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null || battle.getBattleId() <= 0) {
            return;
        }
        var session = battleSession;
        if (session == null) {
            return;
        }

        final long uid = userId;
        final int hid = (heroId != null) ? heroId : 0;

        // 强 A 形态：只投递 command。
        session.submitCommand(new SelectHeroCommand(this, uid, hid));
    }

    /** 选择符文页：入口层校验后投递 command 委托 selectRunePage。 */
    public void handleSelectRunePage(Long userId, Integer runePageIndex) {
        if (userId == null || userId <= 0) {
            return;
        }
        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null || battle.getBattleId() <= 0) {
            return;
        }
        var session = battleSession;
        if (session == null) {
            return;
        }

        final long uid = userId;
        final int page = (runePageIndex != null) ? runePageIndex : 0;

        // 强 A 形态：只投递 command。
        session.submitCommand(new SelectRunePageCommand(this, uid, page));
    }

    /** 加载完成：投递 command 标记完成并按重连状态回放下行快照。 */
    public void handleLoadBattleComplete(Long userId) {
        if (userId == null || userId <= 0) {
            return;
        }
        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null || battle.getBattleId() <= 0) {
            return;
        }
        var session = battleSession;
        if (session == null) {
            return;
        }

        final long uid = userId;

        // 强 A 形态：只投递 command。
        session.submitCommand(new LoadBattleCompleteCommand(this, uid));
    }

    /**
     * 祭坛业务触发入口：对齐 C++ `ReportAltarStrawSolder -> ReportStrawSolder/StrawSolder`。
     */
    public void handleReportAltarStrawSolder(Long userId, GCToSS.ReportAltarStrawSolder msg) {
        if (userId == null || userId <= 0 || msg == null || !msg.hasIndex() || !msg.hasType()) {
            return;
        }

        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null || battle.getBattleId() <= 0) {
            return;
        }

        var session = battleSession;
        if (session == null) {
            return;
        }

        final long uid = userId;
        final int altarId = msg.getIndex();
        final int objType = msg.getType();
        session.submitCommand(new ReportAltarStrawSolderCommand(uid, altarId, objType));
    }

    /**
     * Guide 步骤消息：驱动战场事件规则状态切换（对齐 C++ OnMsgFromGC_AskSSGuideStepComp -> CheckBornSolderOrHero）。
     * <p>
     * 当前收口"可受击规则"分支：

     * - ebornhero：开启玩家英雄无敌（对应 C++ 出生 AI 英雄后的阶段保护）；
     * - ebornsolder：按 `mapId + stepId` 启用可配置出兵（对齐 C++ `AddGuideNpc`）；
     * - nextstep/ecomptask：关闭玩家英雄无敌，并按 stepId 触发 closeborn 关停出兵（对齐 C++ `CheckStopBornSolder`）；
     * - ecomptask：按 stepId + mapId 命中配置，放开对应建筑类型受击（含 objType/atkType 约束）。

     */
    public void handleGuideStepComp(Long userId, GCToSS.AskSSGuideStepComp msg) {
        if (userId == null || userId <= 0 || msg == null) {
            return;
        }

        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null || battle.getBattleId() <= 0) {
            return;
        }

        var session = battleSession;
        if (session == null) {
            return;
        }

        final long uid = userId;
        session.submitCommand(new GuideStepCompCommand(uid, msg));

    }

    /** 断线清理：仅投递 battle command；无会话时丢弃，SHALL NOT 就地写战斗状态。 */
    public void handlePlayerDisconnect(Long userId) {
        if (userId == null || userId <= 0) {
            return;
        }

        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle != null && battle.getBattleId() > 0) {
            var session = battleSession;
            if (session != null) {
                final long uid = userId;

                // 强 A 形态：断线清理也尽量收口到 battle command。
                session.submitCommand(new PlayerDisconnectCommand(battleService, uid));
                return;
            }
        }

        // 无会话即无战斗可写；netinfo 清理由离线消息入口承担，SHALL NOT 在此就地写战斗状态
        LOGGER.warn("Player disconnect without battle session, ignored: userId={}", userId);
    }

    /**
     * GM / 客户端快速结束（对齐 C++ OnMsgFromGC_AskQuickBattleEnd，SSBattleMgr_GCMsg.cpp:285-295）。
     *
     * <p>C++ 语义：胜方 = 发起者英雄所在阵营，结束类型 eBattleEnd_Guide_AskGoHall。
     */
    public void handleQuickBattleEnd(Long userId) {
        if (userId == null || userId <= 0) {
            return;
        }
        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null || battle.getBattleId() <= 0) {
            LOGGER.warn("[QUICK_END] battle not found: userId={}", userId);
            return;
        }

        int winnerCamp = resolveHeroCamp(battle.getBattleId(), userId);
        if (winnerCamp <= 0) {
            LOGGER.warn("[QUICK_END] hero camp unresolved: userId={}, battleId={}", userId, battle.getBattleId());
            return;
        }

        LOGGER.info("[QUICK_END] request: userId={}, battleId={}, winnerCamp={}", userId, battle.getBattleId(),
            winnerCamp);

        // 对齐线程归属规范：结束流程会写战斗状态与终态，SHALL 投递 command 由 owner 线程执行。
        var session = battleSession;
        if (session == null) {
            LOGGER.warn("[QUICK_END] battle session missing: userId={}, battleId={}",
                userId, battle.getBattleId());
            return;
        }

        final long battleId = battle.getBattleId();
        final int camp = winnerCamp;
        final long uid = userId;
        session.submitCommand(new QuickBattleEndCommand(battleService, battleId, camp, uid));
    }

    private int resolveHeroCamp(long battleId, long userId) {
        var session = battleSession;
        if (session == null) {
            return 0;
        }
        Long heroObjGuid = session.getCapabilityBundle().getPlayerHeroObjGuid(userId);
        if (heroObjGuid == null || heroObjGuid <= 0) {
            return 0;
        }
        GameUnit unit = session.getCapabilityBundle().getUnit(heroObjGuid);
        if (unit == null || unit.getCamp() == null) {
            return 0;
        }
        return unit.getCamp().getCode();
    }

    void runLoadBattleComplete(BattleSession session, long uid) {
        try {
            BattleUserInfo userInfo = battleService.getPlayerBattleStats(uid);
            boolean shouldReplayReconnectWorld = userInfo != null && battleUserInfoService.getReconnected(userInfo);

            battleService.markPlayerLoadComplete(uid);

            BattleInfo currentBattle = battleService.getUserBattle(uid);
            boolean battleAlreadyPlaying = session.getBattleState() == BattleState.IN_PROGRESS
                || (currentBattle != null && battleInfoService.getStatus(currentBattle) == BattleState.IN_PROGRESS);
            if (shouldReplayReconnectWorld && battleAlreadyPlaying) {
                session.getCapabilityBundle().sendReconnectWorldSnapshots(uid);
                if (userInfo != null) {
                    userInfo.setReconnected(false);
                }
            }

        } catch (Exception e) {
            LOGGER.error("Exception in load-complete", e);
        }
    }

    void runSelectRunePage(BattleSession session, long uid, int page) {
        try {
            battleService.selectRunePage(uid, page);
        } catch (Exception e) {
            LOGGER.error("Exception in select-rune-page", e);
        }
    }

    void runSelectHero(BattleSession session, long uid, int hid) {
        try {
            boolean success = battleService.selectHero(uid, hid);
            if (!success) {
                // 常见原因：迟到包（状态已 LOADING）/重复选择/非法 heroId，避免刷 WARN
                if (LOGGER.isDebugEnabled()) {
                    LOGGER.debug("handleSelectHero rejected: userId={} heroId={}", uid, hid);
                }
            }
        } catch (Exception e) {
            LOGGER.error("Exception in lock-hero", e);
        }
    }

    void runTrySelectHero(BattleSession session, long uid, int hid) {
        try {
            boolean success = battleService.trySelectHero(uid, hid);
            if (!success) {
                LOGGER.warn(
                    "handleTrySelectHero: battleService.trySelectHero returned false for userId={} heroId={}", uid,
                    hid);
            }
        } catch (Exception e) {
            LOGGER.error("Exception in try-select-hero", e);
        }
    }

    void runSelectCharacter(BattleSession session, long uid, Long cid, Integer hid) {
        try {
            BattleUserInfo userInfo = battleService.getPlayerBattleStats(uid);
            if (userInfo != null) {
                battleUserInfoService.setCharacterId(userInfo, cid);
                userInfo.setCharacterTypeId(hid);
                userInfo.setHeroChoosed(true);
            }
        } catch (Exception e) {
            LOGGER.error("Exception in select-role", e);
        }
    }
}
