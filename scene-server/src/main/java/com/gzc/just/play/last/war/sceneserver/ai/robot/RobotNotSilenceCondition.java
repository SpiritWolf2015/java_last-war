package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 瀵归綈 C++ `SSBTreeCon_NotSilence(80017)`锛氭湭琚矇榛橈紙闈炴櫘鏀绘妧鑳藉彲鐢級銆?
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
