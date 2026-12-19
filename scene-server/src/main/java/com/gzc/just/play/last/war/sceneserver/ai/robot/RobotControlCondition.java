package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 对齐 C++ `SSBTreeCon_Control(80005)`：是否处于“被控”状态。
 * <p>
 * Java 侧最小对齐：underControl/stunned/rooted 任一成立即视为被控。
 */
public class RobotControlCondition extends ConditionNode {

    private final GameUnitQueryService gameUnitQueryService;

    public RobotControlCondition(String name, BattleAiNodeDeps deps) {
        super(name);
        this.gameUnitQueryService = deps.getGameUnitQueryService();
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        if (unit == null || unit.isDead()) {
            return Result.FAILURE;
        }
        boolean controlled = gameUnitQueryService.isUnderControl(unit) || unit.isStunned() || unit.isRooted();
        return controlled ? Result.SUCCESS : Result.FAILURE;
    }
}
