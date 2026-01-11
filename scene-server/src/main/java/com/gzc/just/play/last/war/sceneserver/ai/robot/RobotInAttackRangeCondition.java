package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 判断锁定目标是否在攻击距离内。
 */
public class RobotInAttackRangeCondition extends ConditionNode {

    private static final double ATTACK_RANGE = 4.5;

    public RobotInAttackRangeCondition(String name) {
        super(name);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleSession session = RobotBtUtil.sessionOf(unit);
        if (session == null || unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        Long playerGuid = RobotBtUtil.playerGuidOf(session, unit);
        if (playerGuid == null || playerGuid <= 0) {
            return Result.FAILURE;
        }

        Long locked = session.getLockedTarget(playerGuid);
        if (locked == null || locked <= 0) {
            return Result.FAILURE;
        }

        GameUnit target = session.getUnit(locked);
        if (target == null || target.isDead()) {
            return Result.FAILURE;
        }

        double d2 = RobotBtUtil.dist2(unit, target);
        return d2 <= (ATTACK_RANGE * ATTACK_RANGE) ? Result.SUCCESS : Result.FAILURE;
    }
}
