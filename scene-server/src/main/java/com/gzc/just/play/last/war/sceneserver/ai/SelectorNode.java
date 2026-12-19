package com.gzc.just.play.last.war.sceneserver.ai;

import java.util.ArrayList;
import java.util.List;

import com.gzc.just.play.last.war.sceneserver.battle.system.BehaviorNode;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 选择器节点。
 *
 * 对齐 C++ `CSSBTreeSelector::Travel(...)`：
 * - Condition 是前置 guard，任一失败直接终止本 selector
 * - Action 先缓存为 fallback，不在扫描阶段立即执行
 * - 复合子树成功后，若本层已有 fallback action，则优先返回该动作
 */
public class SelectorNode extends BehaviorNode {

    private final List<BehaviorNode> children = new ArrayList<>();

    public SelectorNode(String name) {
        super(name, NodeType.SELECTOR);
    }

    public void addChild(BehaviorNode child) {
        if (child == null) {
            return;
        }

        // 对齐 C++ `CSSBTreeNode::AddChild`：Condition 尽量靠前，Action 永远靠后。
        if (child.getNodeType() == NodeType.ACTION) {
            children.add(child);
            return;
        }

        for (int i = 0; i < children.size(); i++) {
            BehaviorNode existing = children.get(i);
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

    public void removeChild(BehaviorNode child) {
        children.remove(child);
    }

    public List<BehaviorNode> getChildren() {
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

        ActionNode fallbackAction = null;
        for (BehaviorNode child : children) {
            if (child == null) {
                continue;
            }

            if (child.getNodeType() == NodeType.ACTION) {
                fallbackAction = (ActionNode) child;
                continue;
            }

            TraversalResult childResult = child.traverse(unit, deltaTime);
            if (child.getNodeType() == NodeType.CONDITION) {
                if (!childResult.isMatched()) {
                    return TraversalResult.failure();
                }
                continue;
            }

            if (childResult.isMatched()) {
                return TraversalResult.success(fallbackAction != null ? fallbackAction : childResult.getActionNode());
            }
        }

        return fallbackAction != null ? TraversalResult.success(fallbackAction) : TraversalResult.failure();
    }

    @Override
    public void initialize(GameUnit unit) {
        super.initialize(unit);
        for (BehaviorNode child : children) {
            child.initialize(unit);
        }
    }

    @Override
    public void terminate(GameUnit unit) {
        super.terminate(unit);
        for (BehaviorNode child : children) {
            child.terminate(unit);
        }
    }
}
