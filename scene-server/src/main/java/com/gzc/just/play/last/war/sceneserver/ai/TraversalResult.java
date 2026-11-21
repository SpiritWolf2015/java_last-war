package com.gzc.just.play.last.war.sceneserver.ai;

/**
 * 遍历结果：是否命中，以及本轮最终选中的动作节点。
 */
public class TraversalResult {
    final boolean matched;

    final ActionNode actionNode;

    TraversalResult(boolean matched, ActionNode actionNode) {
        this.matched = matched;
        this.actionNode = actionNode;
    }

    public static TraversalResult success(ActionNode actionNode) {
        return new TraversalResult(true, actionNode);
    }

    public static TraversalResult failure() {
        return new TraversalResult(false, null);
    }

    public boolean isMatched() {
        return matched;
    }

    public ActionNode getActionNode() {
        return actionNode;
    }
}
