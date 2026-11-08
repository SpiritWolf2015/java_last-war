package com.gzc.just.play.last.war.sceneserver.battle.recovery;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 回生类入站消息编排服务（service 层）。
 *
 * <p>承接购买复活英雄消息的入口层参数校验与委托，并在回生成功后回显 Free 状态快照。
 * 本服务为战斗级组件，由战斗对象图在构造时注入本场依赖，不持有跨战斗状态，
 * 不提供全局反查入口。
 */
@BattleScope
public class BattleRecoveryMessageService implements InBattleService {

    /** 复活子域服务：扣钻石与回生计数。 */
    private final BattleRecoveryAppService battleRecoveryAppService;

    /**
     * 由 Dagger 战斗对象图构造。
     *
     * @param battleRecoveryAppService 复活子域服务
     */
    @Inject
    public BattleRecoveryMessageService(BattleRecoveryAppService battleRecoveryAppService) {
        this.battleRecoveryAppService = battleRecoveryAppService;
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

    /** 回显 Free 状态快照（回生等入口的回调）：先取本场的回显服务，未装配则跳过。 */
    private void sendFreeStateSnapshotNow(BattleSession session, long objGuid, GameUnit unit) {
        if (session == null || session.getMoveRejectStateSyncService() == null) {
            return;
        }
        session.getMoveRejectStateSyncService().sendFreeStateSnapshotNow(session, objGuid, unit);
    }
}
