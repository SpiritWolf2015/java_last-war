package com.gzc.just.play.last.war.sceneserver.ai;

import com.gzc.just.play.last.war.sceneserver.battle.system.BehaviorNodeService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 动作节点 - 执行具体的行为动作。
 *
 * 对齐 C++：动作节点在遍历阶段只作为“候选动作”返回，
 * 真正执行发生在复合节点 / 行为树挑中它之后。
 */
public abstract class ActionNode extends BehaviorNodeService {

    public ActionNode(String name) {
        super(name, NodeType.ACTION);
    }

    @Override
    protected final TraversalResult onTraverse(GameUnit unit, long deltaTime) {
        return TraversalResult.success(this);
    }

    @Override
    public abstract Result tick(GameUnit unit, long deltaTime);
}
