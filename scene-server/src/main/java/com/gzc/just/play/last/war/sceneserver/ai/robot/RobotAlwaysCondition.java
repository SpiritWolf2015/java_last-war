package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * Java 侧硬编码兜底树辅助条件：恒成功。
 *
 * 用于在对齐 C++ Sequence“必须包含非 Action 节点”约束时，
 * 给纯动作分支补一个稳定 guard。
 */
public final class RobotAlwaysCondition extends ConditionNode {

    public RobotAlwaysCondition(String name) {
        super(name);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        lastResult = Result.SUCCESS;
        return lastResult;
    }
}
