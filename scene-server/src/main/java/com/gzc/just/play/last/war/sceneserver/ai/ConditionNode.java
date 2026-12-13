package com.gzc.just.play.last.war.sceneserver.ai;

import com.gzc.just.play.last.war.sceneserver.battle.system.BehaviorNodeService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 条件节点 - 用于条件判断。
 *
 * 对齐 C++：条件节点在遍历阶段直接充当 guard，
 * 成功则继续扫描，失败则由父复合节点决定是否立即收敛失败。
 */
public abstract class ConditionNode extends BehaviorNodeService {

    public ConditionNode(String name) {
        super(name, NodeType.CONDITION);
    }

    @Override
    protected final TraversalResult onTraverse(GameUnit unit, long deltaTime) {
        Result result = tick(unit, deltaTime);
        return result == Result.FAILURE ? TraversalResult.failure() : TraversalResult.success(null);
    }

    @Override
    public abstract Result tick(GameUnit unit, long deltaTime);

    public boolean checkCondition(GameUnit unit) {
        Result result = tick(unit, 0);
        return result == Result.SUCCESS;
    }
}
