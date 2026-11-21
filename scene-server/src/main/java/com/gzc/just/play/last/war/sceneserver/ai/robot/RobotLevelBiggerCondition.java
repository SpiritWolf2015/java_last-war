package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * 对齐 C++ `SSBTreeCon_LevelBigger(80030)`：
 * 英雄等级 >= parameters[0] 时成功。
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
