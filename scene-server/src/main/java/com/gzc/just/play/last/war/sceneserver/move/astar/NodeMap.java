package com.gzc.just.play.last.war.sceneserver.move.astar;

import java.util.HashMap;

/** NodeMap（自 AStarPathFinder 拆分出的顶层类型）。 */
public class NodeMap {
    final HashMap<Integer, Node> map = new HashMap<>();

    Node getOrCreate(int x, int y) {
        int key = (x << 16) ^ (y & 0xffff);
        Node n = map.get(key);
        if (n == null) {
            n = new Node(x, y);
            map.put(key, n);
        }
        return n;
    }
}
