package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 对齐 C++ `SSBTreeCon_Dead(80006)`：单位是否处于死亡态。
 */
public class RobotDeadCondition extends ConditionNode {

    public RobotDeadCondition(String name) {
        super(name);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        if (unit == null) {
            return Result.FAILURE;
        }
        return unit.isDead() ? Result.SUCCESS : Result.FAILURE;
    }
}
