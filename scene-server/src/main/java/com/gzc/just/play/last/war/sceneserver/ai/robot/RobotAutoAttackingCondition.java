package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 对齐 C++ `SSBTreeCon_AutoAttacking(80037)`：是否处于自动普攻流程。
 * <p>
 * Java 侧最小对齐：若处于技能态且 skillId==普攻技能，则认为在自动普攻。
 */
public class RobotAutoAttackingCondition extends ConditionNode {

    private static final int NORMAL_ATTACK_SKILL_ID = 1001;

    public RobotAutoAttackingCondition(String name) {
        super(name);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        if (unit == null || unit.isDead()) {
            return Result.FAILURE;
        }
        if (!unit.isInSkillSyncState()) {
            return Result.FAILURE;
        }
        return unit.getSkillSyncSkillId() == NORMAL_ATTACK_SKILL_ID ? Result.SUCCESS : Result.FAILURE;
    }
}
