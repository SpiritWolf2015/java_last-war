package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 瀵归綈 C++ `SSBTreeCon_EnemyTargetHpLowerThanHit(80036)`锛?
 * 閿佸畾鐩爣闇€涓烘晫鏂逛笖鐩爣褰撳墠琛€閲?<= 鑻遍泟褰撳墠鐗╃悊鏀诲嚮銆?
 */
public class RobotEnemyTargetHpLowerThanHitCondition extends ConditionNode {

    public RobotEnemyTargetHpLowerThanHitCondition(String name) {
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
        if (!GameObjectCamp.isEnemy(unit.getCamp(), target.getCamp())) {
            return Result.FAILURE;
        }

        return target.getCurrentHealth() <= unit.getAttack() ? Result.SUCCESS : Result.FAILURE;
    }
}
