package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * Java 渚х‖缂栫爜鍏滃簳鏍戣緟鍔╂潯浠讹細褰撳墠浠嶆寔鏈変竴涓湁鏁堟晫鏂归攣瀹氱洰鏍囥€?
 */
final class RobotHasLockedTargetCondition extends ConditionNode {

    RobotHasLockedTargetCondition(String name) {
        super(name);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleSession session = RobotBtUtil.sessionOf(unit);
        if (session == null || unit == null || unit.isDead()) {
            lastResult = Result.FAILURE;
            return lastResult;
        }

        Long playerGuid = RobotBtUtil.playerGuidOf(session, unit);
        if (playerGuid == null || playerGuid <= 0) {
            lastResult = Result.FAILURE;
            return lastResult;
        }

        Long locked = session.getLockedTarget(playerGuid);
        GameUnit lockedUnit = (locked != null && locked > 0) ? session.getUnit(locked) : null;
        lastResult = (lockedUnit != null
                && !lockedUnit.isDead()
                && GameObjectCamp.isEnemy(unit.getCamp(), lockedUnit.getCamp()))
                ? Result.SUCCESS
                : Result.FAILURE;
        return lastResult;
    }
}
