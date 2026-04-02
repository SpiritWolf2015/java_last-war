package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 瀵归綈 C++ `SSBTreeCon_Moving(80007)`锛氭槸鍚﹀浜庣Щ鍔ㄧ姸鎬併€?
 */
public class RobotMovingCondition extends ConditionNode {

    public RobotMovingCondition(String name) {
        super(name);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        if (unit == null || unit.isDead()) {
            return Result.FAILURE;
        }
        return unit.isMoving() ? Result.SUCCESS : Result.FAILURE;
    }
}
