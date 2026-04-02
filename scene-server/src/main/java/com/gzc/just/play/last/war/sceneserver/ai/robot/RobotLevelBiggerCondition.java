package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * 瀵归綈 C++ `SSBTreeCon_LevelBigger(80030)`锛?
 * 鑻遍泟绛夌骇 >= parameters[0] 鏃舵垚鍔熴€?
 */
public class RobotLevelBiggerCondition extends ConditionNode {

    private final int minLevel;

    public RobotLevelBiggerCondition(String name, int minLevel) {
        super(name);
        this.minLevel = minLevel;
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        if (!(unit instanceof Hero hero) || unit.isDead()) {
            return Result.FAILURE;
        }
        return hero.getLevel() >= minLevel ? Result.SUCCESS : Result.FAILURE;
    }
}
