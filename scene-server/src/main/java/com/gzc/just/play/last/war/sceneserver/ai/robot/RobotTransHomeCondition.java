package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 对齐 C++ `SSBTreeCon_TransHome(80010)`：是否处于回城技能流程。
 * <p>
 * Java 侧最小对齐：用 SkillSyncState 快照判断当前 running skillId 是否为指定技能。
 */
public class RobotTransHomeCondition extends ConditionNode {

    private final int transHomeSkillId;

    public RobotTransHomeCondition(String name, int transHomeSkillId) {
        super(name);
        this.transHomeSkillId = transHomeSkillId;
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        if (unit == null || unit.isDead()) {
            return Result.FAILURE;
        }
        if (transHomeSkillId <= 0) {
            return Result.FAILURE;
        }
        if (!unit.isInSkillSyncState()) {
            return Result.FAILURE;
        }
        return unit.getSkillSyncSkillId() == transHomeSkillId ? Result.SUCCESS : Result.FAILURE;
    }
}
