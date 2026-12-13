package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.ai.NodeType;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.ai.TraversalResult;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 行为树节点基类 - 所有行为树节点的父类
 *
 * 机器人行为树对齐 C++ `SSBTree*`：
 * - 条件节点只做 guard 判定
 * - 动作节点在遍历阶段只“产出动作”，不立即执行
 * - 复合节点负责从子树中选出最终动作
 */
public abstract class BehaviorNodeService implements InBattleService {

    protected String name;

    protected NodeType nodeType;

    protected Result lastResult = Result.FAILURE;

    public BehaviorNodeService(String name, NodeType nodeType) {
        this.name = name;
        this.nodeType = nodeType;
    }

    /**
     * 执行节点逻辑。
     *
     * 对叶子节点：直接执行条件/动作。
     * 对复合节点：先遍历选出动作，再仅执行一次最终动作。
     */
    public abstract Result tick(GameUnit unit, long deltaTime);

    /**
     * 遍历子树并返回“是否命中 + 最终动作”。
     */
    public final TraversalResult traverse(GameUnit unit, long deltaTime) {
        TraversalResult result = onTraverse(unit, deltaTime);
        return result != null ? result : TraversalResult.failure();
    }

    /**
     * 子类可重写自己的遍历语义；默认退化为普通 tick 结果。
     */
    protected TraversalResult onTraverse(GameUnit unit, long deltaTime) {
        Result result = tick(unit, deltaTime);
        return result == Result.FAILURE ? TraversalResult.failure() : TraversalResult.success(null);
    }

    /**
     * 执行遍历阶段选出的最终动作。
     */
    protected final Result executeTraversal(GameUnit unit, long deltaTime, TraversalResult traversalResult) {
        if (traversalResult == null || !traversalResult.isMatched()) {
            lastResult = Result.FAILURE;
            return lastResult;
        }
        ActionNode actionNode = traversalResult.getActionNode();
        if (actionNode == null) {
            lastResult = Result.FAILURE;
            return lastResult;
        }
        lastResult = actionNode.tick(unit, deltaTime);
        return lastResult;
    }

    public void initialize(GameUnit unit) {
        this.lastResult = Result.FAILURE;
    }

    public void terminate(GameUnit unit) {
        this.lastResult = Result.FAILURE;
    }

    public String getName() {
        return name;
    }

    public NodeType getNodeType() {
        return nodeType;
    }

    public Result getLastResult() {
        return lastResult;
    }
}
