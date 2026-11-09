package com.gzc.just.play.last.war.sceneserver.battle.handler;

import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.action.BattleSpecialActionAppService;
import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleCombatAppService;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleEntryAppService;
import com.gzc.just.play.last.war.sceneserver.battle.goods.BattleGoodsService;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.phase.BattlePhaseAppService;
import com.gzc.just.play.last.war.sceneserver.battle.recovery.BattleRecoveryAppService;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;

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

    private static final int ERR_INVALID_BATTLE = 2;

    private static final int ERR_JOIN_FAILED = 3;

    private static final int ERR_NOT_IN_BATTLE = 4;

    private static final int ERR_INVALID_DIR = 5;

    private static final double EPS = 1e-6;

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

}
