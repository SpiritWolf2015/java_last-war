package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 对齐 C++ `SSBTreeCon_SelfHPLower(80012)`：
 * 当前血量百分比小于阈值时返回 SUCCESS。
 */
public class RobotSelfHPLowerCondition extends ConditionNode {

    private final int hpPercentThreshold;

    public RobotSelfHPLowerCondition(String name, int hpPercentThreshold) {
        super(name);
        this.hpPercentThreshold = hpPercentThreshold;
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        if (unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        int maxHp = unit.getMaxHealth();
        if (maxHp <= 0) {
            return Result.FAILURE;
        }

        double hpPercent = (double) unit.getCurrentHealth() * 100.0 / (double) maxHp;
        return hpPercent < hpPercentThreshold ? Result.SUCCESS : Result.FAILURE;
    }
}
