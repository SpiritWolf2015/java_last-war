package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.world.HeroAutoAttackRuntime;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 对齐 C++ `SSBTreeCon_AutoAttacking(80037)`：是否处于自动普攻流程。
 * <p>
 * 与 `Attacking(80009)` 的区别：
 * `80037` 看的是"自动普攻运行态是否已启动"，而不是"普攻技能此刻是否正处于 skill sync using 态"。
 */
public class RobotAutoAttackingCondition extends ConditionNode {

    public RobotAutoAttackingCondition(String name) {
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

        HeroAutoAttackRuntime runtime = session.getAutoAttack(playerGuid);
        if (runtime == null) {
            return Result.FAILURE;
        }

        Long lockedTarget = session.getLockedTarget(playerGuid);
        GameUnit target = (lockedTarget != null && lockedTarget > 0) ? session.getUnit(lockedTarget) : null;
        if (target == null || target.isDead() || target.isReliving()
            || !GameObjectCamp.isEnemy(unit.getCamp(), target.getCamp())) {
            session.clearAutoAttack(playerGuid);
            return Result.FAILURE;
        }

        if (unit.isUnderControl() || unit.isStunned() || unit.isRooted()) {
            session.clearAutoAttack(playerGuid);
            return Result.FAILURE;
        }

        return Result.SUCCESS;
    }
}
