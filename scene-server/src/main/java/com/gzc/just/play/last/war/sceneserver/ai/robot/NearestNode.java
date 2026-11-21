package com.gzc.just.play.last.war.sceneserver.ai.robot;

/** NearestNode（自 RobotPathRuntimeUtils 拆分出的顶层类型）。 */
public class NearestNode {
    final int pathIndex;

    final int nodeIndex;

    NearestNode(int pathIndex, int nodeIndex) {
        this.pathIndex = pathIndex;
        this.nodeIndex = nodeIndex;
    }
}
