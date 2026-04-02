package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 瀵归綈 C++ `SSBTreeCon_CpBigger(80031)`锛?
 * 涓汉 CP >= parameters[0] 鏃舵垚鍔熴€?
 */
public class RobotCpBiggerCondition extends ConditionNode {

    private final int minPersonalCp;

    public RobotCpBiggerCondition(String name, int minPersonalCp) {
        super(name);
        this.minPersonalCp = minPersonalCp;
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        if (unit == null || unit.isDead()) {
            return Result.FAILURE;
        }
        return unit.getPersonalCp() >= minPersonalCp ? Result.SUCCESS : Result.FAILURE;
    }
}
