package com.gzc.just.play.last.war.sceneserver.move.astar;

/** Node（自 AStarPathFinder 拆分出的顶层类型）。 */
public class Node {
    final int x;

    final int y;

    int g;

    int h;

    int f;

    Node parent;

    boolean opened;

    boolean closed;

    int heapIndex = -1;

    Node(int x, int y) {
        this.x = x;
        this.y = y;
    }
}
