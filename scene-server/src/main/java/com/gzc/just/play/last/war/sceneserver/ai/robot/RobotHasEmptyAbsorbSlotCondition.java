package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * 瀵归綈 C++ `SSBTreeCon_HasEmptyAbsorbSlot(80032)`锛?
 * 3 绾у紑鏀剧涓€鍚搁檮妲斤紝7 绾у紑鏀剧浜屽惛闄勬Ы銆?
 */
public class RobotHasEmptyAbsorbSlotCondition extends ConditionNode {

    public RobotHasEmptyAbsorbSlotCondition(String name) {
        super(name);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        if (!(unit instanceof Hero hero) || unit.isDead()) {
            return Result.FAILURE;
        }

        int level = Math.max(0, hero.getLevel());
        if (level < 3) {
            return Result.FAILURE;
        }

        int absorbNum = 0;
        for (int slot = 0; slot < 2; slot++) {
            if (hero.getAbsorbMonsterTypeId(slot) > 0) {
                absorbNum++;
            }
        }

        if (absorbNum >= 2) {
            return Result.FAILURE;
        }
        if (level < 7 && absorbNum >= 1) {
            return Result.FAILURE;
        }
        return Result.SUCCESS;
    }
}
