package com.gzc.just.play.last.war.sceneserver.battle.handler;

import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.action.BattleSpecialActionAppService;
import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleCombatAppService;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleEntryAppService;
import com.gzc.just.play.last.war.sceneserver.battle.goods.BattleGoodsService;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.move.BattleMovementAppService;
import com.gzc.just.play.last.war.sceneserver.battle.move.MoveDirResult;
import com.gzc.just.play.last.war.sceneserver.battle.phase.BattlePhaseAppService;
import com.gzc.just.play.last.war.sceneserver.battle.recovery.BattleRecoveryAppService;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 战斗内消息业务编排（service 层）：承接入站消息的业务委托。
 *
 * <p>对应 C++ SSBattleMgr 中的核心逻辑（进入战斗、移动方向等）。绑定在
 * {@link BattleScope} 内，每场战斗一份；构造时注入本场 {@link BattleSession}，
 * 不再按 playerId 反查其它战斗（F-A 方案 B）。
 */
@BattleScope
public class VirtualThreadBattleMessageHandler implements InBattleService {

    private static final Logger LOGGER = LoggerFactory.getLogger(VirtualThreadBattleMessageHandler.class);

    private static final int ERR_OK = 0;

    private static final int ERR_INVALID_BATTLE = 2;

    private static final int ERR_JOIN_FAILED = 3;

    private static final int ERR_NOT_IN_BATTLE = 4;

    private static final int ERR_INVALID_DIR = 5;

    private static final double EPS = 1e-6;

    /**
     * 英雄移动速度：对齐 C++ {@code HeroCfg.xml} 的 {@code n32BaseMoveSpeed = 720}。
     * <p>
     * 单位是“世界单位 / 秒”，与 {@code GameUnit#updateMove} 的
     * {@code moveDistance = speed * deltaTime / 1000.0} 以及 C++
     * {@code SSMoveObject::CalculateStepMoveTarget} 的
     * {@code dir * (GetNowMoveSped()/1000) * timeDiffMs} 完全一致。
     * 客户端 {@code ConvertPosToVector3} 是 {@code pos / 100}，所以 720 约等于 7.2 m/s。
     * <p>
     * 早先写成 6.0（注释“m/s 粗略值”）实际是 6 世界单位/秒 = 0.06 m/s，
     * 英雄看上去就是“原地旋转不动”。
     */
    public static final double DEFAULT_MOVE_SPEED = 720.0;

    /** 本场战斗根对象：由战斗对象图在构造时注入，替代原先按 playerId 反查其它战斗。 */
    private BattleSession battleSession;

    private BattleService battleService;

    private BattleGoodsService battleGoodsService;

    private BattleRecoveryAppService battleRecoveryAppService;

    private BattleSpecialActionAppService battleSpecialActionAppService;

    private BattleCombatAppService battleCombatAppService;

    private BattleEntryAppService battleEntryAppService;

    private BattlePhaseAppService battlePhaseAppService;

    /**
     * 由 Dagger 战斗对象图构造：本场 {@link BattleSession} 与进程级 Spring bean 一并注入。
     *
     * <p>8 个进程级依赖仍由 Spring 容器持有，经 {@code SpringBridgeModule} 暴露给编译期 DI 图（F-A 方案 B）。
     * 字段保留非 final，供既有定向测试以 {@code ReflectionTestUtils.setField} 注入 mock。
     *
     * @param battleSession                    本场战斗根对象
     * @param battleService                    玩家战斗状态服务
     * @param battleGoodsService               道具服务
     * @param battleRecoveryAppService         复活服务
     * @param battleSpecialActionAppService    特殊行为服务
     * @param battleCombatAppService           战斗服务
     * @param battleEntryAppService            进战服务
     * @param battlePhaseAppService            阶段服务
     */
    @Inject
    public VirtualThreadBattleMessageHandler(BattleSession battleSession,
        BattleService battleService,
        BattleGoodsService battleGoodsService,
        BattleRecoveryAppService battleRecoveryAppService,
        BattleSpecialActionAppService battleSpecialActionAppService,
        BattleCombatAppService battleCombatAppService,
        BattleEntryAppService battleEntryAppService,
        BattlePhaseAppService battlePhaseAppService) {
        this.battleSession = battleSession;
        this.battleService = battleService;
        this.battleGoodsService = battleGoodsService;
        this.battleRecoveryAppService = battleRecoveryAppService;
        this.battleSpecialActionAppService = battleSpecialActionAppService;
        this.battleCombatAppService = battleCombatAppService;
        this.battleEntryAppService = battleEntryAppService;
        this.battlePhaseAppService = battlePhaseAppService;
    }

    /**

     * 处理玩家进入战斗请求（GCToSS.AskEnterBattle）
     * C++ 对应：CSSBattleMgr::OnMsgFromGC_AskEnterBattle -> CSSBattle::PostMsgToGC_EnterBattleState
     */
    public EnterBattleResult handleAskEnterBattle(Long userId,
        Long battleId,
        String nickname,
        Long characterId,
        Long clientTimeMillis) {
        return battleEntryAppService.enterBattle(userId, battleId, nickname, characterId, clientTimeMillis);
    }

    /**
     * 处理玩家移动方向（GCToSS.AskMoveDir）
     * C++ 对应：CSSBattleMgr::OnMsgFromGC_AskMoveDir -> CSSAI_Hero::AskMoveDir
     */
    public MoveDirResult handlePlayerMove(Long userId, Double dirX, Double dirZ) {
        BattleSession session = resolveBattleSession(userId);
        if (session == null || session.getMovementAppService() == null) {
            return BattleMovementAppService.normalizeMoveDir(userId, dirX, dirZ, DEFAULT_MOVE_SPEED);
        }
        return session.getMovementAppService().handlePlayerMove(userId, dirX, dirZ, DEFAULT_MOVE_SPEED);
    }

    /**
     * 定位玩家所在战斗的 BattleSession（per-battle service 的获取入口）。
     *
     * @param userId 玩家 guid
     * @return 玩家所在战斗的会话；玩家不在战斗中时返回 null
     */
    private BattleSession resolveBattleSession(Long userId) {
        if (userId == null || userId <= 0 || battleSession == null) {
            return null;
        }
        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null || battle.getBattleId() <= 0) {
            return null;
        }
        return battleSession;
    }

    /** 回显 Free 状态快照（回生等入口的回调）：先取本场的回显服务，未装配则跳过。 */
    private void sendFreeStateSnapshotNow(BattleSession session, long objGuid, GameUnit unit) {
        if (session == null || session.getMoveRejectStateSyncService() == null) {
            return;
        }
        session.getMoveRejectStateSyncService().sendFreeStateSnapshotNow(session, objGuid, unit);
    }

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
        session.submitCommand(s -> {
            try {
                BattleUserInfo userInfo = battleService.getPlayerBattleStats(uid);
                if (userInfo != null) {
                    userInfo.setCharacterId(cid);
                    userInfo.setCharacterTypeId(hid);
                    userInfo.setHeroChoosed(true);
                }
            } catch (Exception e) {
                LOGGER.error("Exception in select-role", e);
            }
        });
    }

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
        session.submitCommand(s -> {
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
        });
    }

    /** 从战斗信息里定位指定玩家的条目（map 的 key 类型随实现不同，这里按 userId 匹配） */
    private BattleUserInfo findBattleUser(BattleInfo battle, long userId) {
        if (battle == null || battle.getBattleUsers() == null) {
            return null;
        }
        for (BattleUserInfo info : battle.getBattleUsers().values()) {
            if (info != null && info.getUserId() == userId) {
                return info;
            }
        }
        return null;
    }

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
        session.submitCommand(s -> {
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
        });
    }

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
        session.submitCommand(s -> {
            try {
                battleService.selectRunePage(uid, page);
            } catch (Exception e) {
                LOGGER.error("Exception in select-rune-page", e);
            }
        });
    }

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
        session.submitCommand(s -> {
            try {
                BattleUserInfo userInfo = battleService.getPlayerBattleStats(uid);
                boolean shouldReplayReconnectWorld = userInfo != null && userInfo.getReconnected();

                battleService.markPlayerLoadComplete(uid);

                BattleInfo currentBattle = battleService.getUserBattle(uid);
                boolean battleAlreadyPlaying = s.getBattleState() == BattleState.IN_PROGRESS
                    || (currentBattle != null && currentBattle.getStatus() == BattleState.IN_PROGRESS);
                if (shouldReplayReconnectWorld && battleAlreadyPlaying) {
                    s.sendReconnectWorldSnapshots(uid);
                    if (userInfo != null) {
                        userInfo.setReconnected(false);
                    }
                }

            } catch (Exception e) {
                LOGGER.error("Exception in load-complete", e);
            }
        });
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
        session.submitCommand(s -> s.reportAltarStrawSolder(uid, altarId, objType));
    }

    /**
     * Guide 步骤消息：驱动战场事件规则状态切换（对齐 C++ OnMsgFromGC_AskSSGuideStepComp -> CheckBornSolderOrHero）。
     * <p>
     * 当前收口“可受击规则”分支：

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
        session.submitCommand(s -> s.handleGuideStepComp(uid, msg));

    }

    /**
     * AskBuyGoods：对齐 C++ 购买长尾语义，入口层仅保留参数校验并委托给 goods 子域服务。
     */
    public void handleBuyGoods(Long userId, Integer typeId) {
        if (userId == null || userId <= 0 || typeId == null || typeId <= 0) {
            return;
        }
        battleGoodsService.buyGoods(userId, typeId);
    }

    /**
     * AskUseGoods：入口层仅保留参数校验，并通过 goods 子域服务 + combat bridge 复用技能释放链路。
     */
    public void handleUseGoods(Long userId, Integer goodsPos) {
        if (userId == null || userId <= 0 || goodsPos == null || goodsPos < 0) {
            return;
        }
        battleGoodsService.useGoods(userId, goodsPos, battleCombatAppService::attack);
    }

    /**
     * AskSellGoods：对齐 C++ `AskSelGoods`，入口层仅保留参数校验并委托给 goods 子域服务。
     */
    public void handleSellGoods(Long userId, Integer goodsPos) {
        if (userId == null || userId <= 0 || goodsPos == null || goodsPos < 0) {
            return;
        }
        battleGoodsService.sellGoods(userId, goodsPos);
    }

    /**
     * AskMoveGoods：对齐 C++ `AskMoveGoods`，入口层仅保留参数校验并委托给 goods 子域服务。
     */
    public void handleMoveGoods(Long userId, Integer fromPos, Integer toPos) {
        if (userId == null || userId <= 0 || fromPos == null || fromPos < 0 || toPos == null || toPos < 0) {
            return;
        }
        battleGoodsService.moveGoods(userId, fromPos, toPos);
    }

    /**
     * AskBuyRebornHero：入口层仅保留参数校验，并委托给 recovery 子域服务。
     */
    public void handleBuyRebornHero(Long userId) {
        if (userId == null || userId <= 0) {
            return;
        }
        battleRecoveryAppService.buyRebornHero(userId, this::sendFreeStateSnapshotNow);

    }

    /**
     * AskAbsorbMonster：入口层仅保留参数校验，并委托给 special action 子域服务。
     */
    public void handleAbsorbMonster(Long userId, Integer removeSlot) {
        if (userId == null || userId <= 0) {
            return;
        }
        int slot = (removeSlot != null && removeSlot >= 0) ? removeSlot : 0;
        battleSpecialActionAppService.absorbMonster(userId, slot);
    }

    /**
     * AskGasExplosion：最小闭环对齐 C++ 爆气入口。
     */
    public void handleGasExplosion(Long userId) {
        if (userId == null || userId <= 0) {
            return;
        }
        battleSpecialActionAppService.gasExplosion(userId);
    }

    /**
     * 正式开打后：处理玩家攻击/用技能。

     *
     * 现阶段实现目标：
     * - 支持 LockTar 锁定目标 + UseSkill 触发一次伤害
     * - 广播 HPChange（robot-client 已有 handler，可观测）
     */
    public void handlePlayerAttack(Long userId, Long targetIdIgnored, Integer skillId) {
        if (userId == null || userId <= 0) {
            return;
        }
        battleCombatAppService.attack(userId, skillId != null ? skillId : 0);
    }

    /**
     * GCToSS.LockTar：锁定目标。
     */
    public void handleLockTarget(Long userId, Long targetObjGuid) {
        if (userId == null || userId <= 0) {
            return;
        }
        battleCombatAppService.lockTarget(userId, targetObjGuid != null ? targetObjGuid : 0L);
    }

    /**
     * MoveTar：目标点移动。
     */
    public void handleMoveToPosition(Long userId, double x, double z) {
        if (userId == null || userId <= 0) {
            return;
        }
        BattleSession session = resolveBattleSession(userId);
        if (session != null && session.getMovementAppService() != null) {
            session.getMovementAppService().moveTo(userId, x, z, DEFAULT_MOVE_SPEED);
        }
    }

    public void handleStopMove(Long userId) {
        if (userId == null || userId <= 0) {
            return;
        }
        BattleSession session = resolveBattleSession(userId);
        if (session != null && session.getMovementAppService() != null) {
            session.getMovementAppService().stopMove(userId);
        }
    }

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
                session.submitCommand(s -> battleService.handlePlayerDisconnection(uid));
                return;
            }
        }

        battleService.handlePlayerDisconnection(userId);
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
        session.submitCommand(s -> battleService.finishBattleById(battleId, camp, "quickBattleEnd:userId=" + uid));
    }

    private int resolveHeroCamp(long battleId, long userId) {
        var session = battleSession;
        if (session == null) {
            return 0;
        }
        Long heroObjGuid = session.getPlayerHeroObjGuid(userId);
        if (heroObjGuid == null || heroObjGuid <= 0) {
            return 0;
        }
        GameUnit unit = session.getUnit(heroObjGuid);
        if (unit == null || unit.getCamp() == null) {
            return 0;
        }
        return unit.getCamp().getCode();
    }

    // ===== 结果封装 =====

    public static class EnterBattleResult {
        private int errorCode;

        private boolean reconnect;

        private GSToGC.NotifyReconnectInfo reconnectInfo;

        private GSToGC.HeroList heroList;

        private GSToGC.BattleStateChange battleStateChange;

        public int getErrorCode() {
            return errorCode;
        }

        public void setErrorCode(int errorCode) {
            this.errorCode = errorCode;
        }

        public boolean isReconnect() {
            return reconnect;
        }

        public void setReconnect(boolean reconnect) {
            this.reconnect = reconnect;
        }

        public GSToGC.NotifyReconnectInfo getReconnectInfo() {
            return reconnectInfo;
        }

        public void setReconnectInfo(GSToGC.NotifyReconnectInfo reconnectInfo) {
            this.reconnectInfo = reconnectInfo;
        }

        public GSToGC.HeroList getHeroList() {
            return heroList;
        }

        public void setHeroList(GSToGC.HeroList heroList) {
            this.heroList = heroList;
        }

        public GSToGC.BattleStateChange getBattleStateChange() {
            return battleStateChange;
        }

        public void setBattleStateChange(GSToGC.BattleStateChange battleStateChange) {
            this.battleStateChange = battleStateChange;
        }

        public boolean isSuccess() {
            return errorCode == ERR_OK;
        }
    }

}
