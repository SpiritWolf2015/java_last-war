package com.gzc.just.play.last.war.sceneserver.ai;

import java.util.ArrayList;
import java.util.List;

import com.gzc.just.play.last.war.sceneserver.battle.system.BehaviorNodeService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 序列器节点。
 *
 * 对齐 C++ `CSSBTreeSequence::Travel(...)`：
 * - 所有子节点都必须通过
 * - 必须至少包含一个非 Action 节点充当前置条件/复合判断
 * - 最终必须产出一个动作节点，且本层 direct action 优先级高于子树动作
 */
public class SequenceNode extends BehaviorNodeService {

    private final List<BehaviorNodeService> children = new ArrayList<>();

    public SequenceNode(String name) {
        super(name, NodeType.SEQUENCE);
    }

    public void addChild(BehaviorNodeService child) {
        if (child == null) {
            return;
        }

        // 对齐 C++ `CSSBTreeNode::AddChild`：Condition 尽量靠前，Action 永远靠后。
        if (child.getNodeType() == NodeType.ACTION) {
            children.add(child);
            return;
        }

        for (int i = 0; i < children.size(); i++) {
            BehaviorNodeService existing = children.get(i);
            if (existing == null) {
                continue;
            }

            if (child.getNodeType() == NodeType.CONDITION && existing.getNodeType() != NodeType.CONDITION) {
                children.add(i, child);
                return;
            }

            if (existing.getNodeType() == NodeType.ACTION
                && (child.getNodeType() == NodeType.SELECTOR
                    || child.getNodeType() == NodeType.SEQUENCE
                    || child.getNodeType() == NodeType.PARALLEL)) {
                children.add(i, child);
                return;
            }
        }

        children.add(child);
    }

    public void removeChild(BehaviorNodeService child) {
        children.remove(child);
    }

    public List<BehaviorNodeService> getChildren() {
        return new ArrayList<>(children);
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        return executeTraversal(unit, deltaTime, traverse(unit, deltaTime));
    }

    @Override
    protected TraversalResult onTraverse(GameUnit unit, long deltaTime) {
        if (children.isEmpty()) {
            return TraversalResult.failure();
        }

        ActionNode directAction = null;
        ActionNode nestedAction = null;
        int nonActionCount = 0;

        for (BehaviorNodeService child : children) {
            if (child == null) {
                continue;
            }

            if (child.getNodeType() != NodeType.ACTION) {
                nonActionCount++;
            }

            TraversalResult childResult = child.traverse(unit, deltaTime);
            if (!childResult.isMatched()) {
                return TraversalResult.failure();
            }

            if (child.getNodeType() == NodeType.ACTION) {
                directAction = (ActionNode) child;
            }
            if (childResult.getActionNode() != null) {
                nestedAction = childResult.getActionNode();
            }
        }

        ActionNode finalAction = directAction != null ? directAction : nestedAction;
        if (finalAction == null || nonActionCount == 0) {
            return TraversalResult.failure();
        }
        return TraversalResult.success(finalAction);
    }

    @Override
    public void initialize(GameUnit unit) {
        super.initialize(unit);
        for (BehaviorNodeService child : children) {
            child.initialize(unit);
        }
    }

    @Override
    public void terminate(GameUnit unit) {
        super.terminate(unit);
        for (BehaviorNodeService child : children) {
            child.terminate(unit);
        }
    }
}
