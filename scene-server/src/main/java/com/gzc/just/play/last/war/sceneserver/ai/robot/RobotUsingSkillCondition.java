package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitUtils;

/**
 * 对齐 C++ `SSBTreeCon_UsingSkill(80038)`：是否处于施法/技能态。
 * <p>
 * Java 侧最小对齐：使用 {@link GameUnit#isInSkillSyncState()} 快照。
 */
public class RobotUsingSkillCondition extends ConditionNode {

    public RobotUsingSkillCondition(String name) {
        super(name);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        if (unit == null || unit.isDead()) {
            return Result.FAILURE;
        }
        return GameUnitUtils.isInSkillSyncState(unit) ? Result.SUCCESS : Result.FAILURE;
    }
}
