package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;

/** PathSelection（自 RobotPathRuntimeService 拆分出的顶层类型）。 */
public final class PathSelection {
    final int pathIndex;

    final int nodeIndex;

    final boolean forward;

    final Position target;

    public PathSelection(int pathIndex, int nodeIndex, boolean forward, Position target) {
        this.pathIndex = pathIndex;
        this.nodeIndex = nodeIndex;
        this.forward = forward;
        this.target = target;
    }

    public int getPathIndex() {
        return pathIndex;
    }

    public int getNodeIndex() {
        return nodeIndex;
    }

    public boolean isForward() {
        return forward;
    }

    public Position getTarget() {
        return target;
    }
}
