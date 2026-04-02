package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 瀵归綈 C++ `SSBTreeCon_Control(80005)`锛氭槸鍚﹀浜庘€滆鎺р€濈姸鎬併€?
 * <p>
 * Java 渚ф渶灏忓榻愶細underControl/stunned/rooted 浠讳竴鎴愮珛鍗宠涓鸿鎺с€?
 */
public class RobotControlCondition extends ConditionNode {

    public RobotControlCondition(String name) {
        super(name);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        if (unit == null || unit.isDead()) {
            return Result.FAILURE;
        }
        boolean controlled = unit.isUnderControl() || unit.isStunned() || unit.isRooted();
        return controlled ? Result.SUCCESS : Result.FAILURE;
    }
}
