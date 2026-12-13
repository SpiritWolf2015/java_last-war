package com.gzc.just.play.last.war.sceneserver.ai.robot;

/** NearestNode（自 RobotPathRuntimeService 拆分出的顶层类型）。 */
public class NearestNode {
    public final int pathIndex;

    public final int nodeIndex;

    public NearestNode(int pathIndex, int nodeIndex) {
        this.pathIndex = pathIndex;
        this.nodeIndex = nodeIndex;
    }
}
