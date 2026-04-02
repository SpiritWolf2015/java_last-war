package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

import java.util.concurrent.ThreadLocalRandom;

/**
 * 瀵归綈 C++ `SSBTreeCon_Random(80029)`锛?
 * `parameters[0] <= Random(0..100)` 鏃舵垚鍔熴€?
 */
public class RobotRandomCondition extends ConditionNode {

    private final int threshold;

    public RobotRandomCondition(String name, int threshold) {
        super(name);
        this.threshold = threshold;
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        if (unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        BattleSession session = RobotBtUtil.sessionOf(unit);
        int roll = session != null ? session.nextRandomInt(101) : ThreadLocalRandom.current().nextInt(101);
        return threshold <= roll ? Result.SUCCESS : Result.FAILURE;
    }
}
