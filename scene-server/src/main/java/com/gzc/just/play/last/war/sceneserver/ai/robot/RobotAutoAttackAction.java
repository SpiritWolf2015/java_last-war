package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMessageGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerIntentLookup;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 自动攻击：在攻击距离内周期性发送 AskAttack；并间歇性发送 UseSkill 以覆盖技能链路。
 */
public class RobotAutoAttackAction extends ActionNode {

    private final GameUnitQueryService gameUnitQueryService;

    public RobotAutoAttackAction(String name, BattleAiNodeDeps deps) {

        super(name);
        this.gameUnitQueryService = deps.getGameUnitQueryService();
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattlePlayerIntentLookup intentSession = gameUnitQueryService.getPlayerIntent(unit);
        BattleMessageGateway messageSession = gameUnitQueryService.getMessageGateway(unit);
        if (intentSession == null || unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        Long playerGuid = RobotBtUtil.playerGuidOf(unit);
        if (playerGuid == null || playerGuid <= 0) {
            return Result.FAILURE;
        }

        long lockedTarget = unit.getLockedTargetObjGuid();
        if (lockedTarget > 0) {
            intentSession.setAutoAttack(playerGuid, lockedTarget,
                RobotBtUtil.nowMillis(gameUnitQueryService.getIdentity(unit), unit));
        }

        // 普攻入口：对齐 C++ `AskStartAutoAttack()` 的“启动自动普攻流程”意图。
        messageSession.submitMessage(playerGuid, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAttack_VALUE, new byte[0]);
        return Result.RUNNING;

    }
}
