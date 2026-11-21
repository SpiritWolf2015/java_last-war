package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 对齐 C++ `SSBTreeCon_NotSilence(80017)`：未被沉默（非普攻技能可用）。
 */
public class RobotNotSilenceCondition extends ConditionNode {

    public RobotNotSilenceCondition(String name) {
        super(name);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        if (unit == null || unit.isDead()) {
            return Result.FAILURE;
        }
        return unit.isSilenced() ? Result.FAILURE : Result.SUCCESS;
    }
}
