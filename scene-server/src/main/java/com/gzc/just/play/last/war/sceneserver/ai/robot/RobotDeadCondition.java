package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 瀵归綈 C++ `SSBTreeCon_Dead(80006)`锛氬崟浣嶆槸鍚﹀浜庢浜℃€併€?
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
