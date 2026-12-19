package com.gzc.just.play.last.war.sceneserver.ai.robot;

import java.util.concurrent.ThreadLocalRandom;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 对齐 C++ `SSBTreeCon_Random(80029)`：
 * `parameters[0] <= Random(0..100)` 时成功。
 */
public class RobotRandomCondition extends ConditionNode {

    private final GameUnitQueryService gameUnitQueryService;

    private final int threshold;

    public RobotRandomCondition(String name, int threshold, BattleAiNodeDeps deps) {
        super(name);
        this.gameUnitQueryService = deps.getGameUnitQueryService();
        this.threshold = threshold;
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        if (unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        BattleIdentityAccess session = gameUnitQueryService.getIdentity(unit);
        int roll = session != null ? session.nextRandomInt(101) : ThreadLocalRandom.current().nextInt(101);
        return threshold <= roll ? Result.SUCCESS : Result.FAILURE;
    }
}
