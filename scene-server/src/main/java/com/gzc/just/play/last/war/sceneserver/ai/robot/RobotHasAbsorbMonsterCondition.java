package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * 瀵归綈 C++ `SSBTreeCon_HasAbsorbMonster(80027)`锛?
 * 鍙浠讳竴鍚搁檮妲芥湁鎬墿锛坢onsterTypeId != 0锛夊嵆杩斿洖 SUCCESS銆?
 */
public class RobotHasAbsorbMonsterCondition extends ConditionNode {

    public RobotHasAbsorbMonsterCondition(String name) {
        super(name);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        if (!(unit instanceof Hero hero) || hero.isDead()) {
            return Result.FAILURE;
        }

        for (int i = 0; i < 2; i++) {
            if (hero.getAbsorbMonsterTypeId(i) != 0) {
                return Result.SUCCESS;
            }
        }
        return Result.FAILURE;
    }
}
