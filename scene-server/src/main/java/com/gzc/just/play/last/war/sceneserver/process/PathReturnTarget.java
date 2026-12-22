package com.gzc.just.play.last.war.sceneserver.process;

/** PathReturnTarget（自 AiBehaviorService 拆分出的顶层类型）。 */
public class PathReturnTarget {
    final float x;

    final float z;

    final int nextIndex;

    PathReturnTarget(float x, float z, int nextIndex) {
        this.x = x;
        this.z = z;
        this.nextIndex = nextIndex;
    }
}
