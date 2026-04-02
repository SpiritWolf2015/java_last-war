package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 瀵归綈 C++ `SSBTreeCon_SelfHPLower(80012)`锛?
 * 褰撳墠琛€閲忕櫨鍒嗘瘮灏忎簬闃堝€兼椂杩斿洖 SUCCESS銆?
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
