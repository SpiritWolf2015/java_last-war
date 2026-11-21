package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitUtils;

/**
 * 对齐 C++ `SSBTreeCon_Control(80005)`：是否处于“被控”状态。
 * <p>
 * Java 侧最小对齐：underControl/stunned/rooted 任一成立即视为被控。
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
        boolean controlled = GameUnitUtils.isUnderControl(unit) || unit.isStunned() || unit.isRooted();
        return controlled ? Result.SUCCESS : Result.FAILURE;
    }
}
