package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 对齐 C++ `SSBTreeCon_CheckAttackTarget(80043)`：
 * 当前攻击目标存在，且与 LockedTarget 一致时成功。
 */
public class RobotCheckAttackTargetCondition extends ConditionNode {

    private static final int NORMAL_ATTACK_SKILL_ID = 1001;

    public RobotCheckAttackTargetCondition(String name) {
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

        long attackTarget = unit.getCurrentAttackerObjGuid();
        if (attackTarget <= 0 && unit.isInSkillSyncState() && unit.getSkillSyncSkillId() == NORMAL_ATTACK_SKILL_ID) {
            attackTarget = unit.getSkillSyncTargetGuid();
        }

        return attackTarget > 0 && attackTarget == locked ? Result.SUCCESS : Result.FAILURE;
    }
}
