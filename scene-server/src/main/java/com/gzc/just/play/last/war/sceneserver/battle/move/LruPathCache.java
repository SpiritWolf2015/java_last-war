package com.gzc.just.play.last.war.sceneserver.battle.move;

import java.util.LinkedHashMap;
import java.util.List;

import com.gzc.just.play.last.war.sceneserver.move.astar.AStarPathResult;

/** LruPathCache（自 BattlePathCacheService 拆分出的顶层类型）。 */
public class LruPathCache {
    final int maxEntries;

    final LinkedHashMap<Long, List<AStarPathResult.Cell>> map;

    LruPathCache(int maxEntries) {
        this.maxEntries = Math.max(16, maxEntries);
        this.map = new LinkedHashMap<>(256, 0.75f, true);
    }

    public List<AStarPathResult.Cell> get(long key) {
        return map.get(key);
    }

    public void put(long key, List<AStarPathResult.Cell> path) {
        if (path == null || path.isEmpty()) {
            return;
        }
        map.put(key, List.copyOf(path));
        if (map.size() > maxEntries) {
            java.util.Iterator<Long> it = map.keySet().iterator();
            if (it.hasNext()) {
                it.next();
                it.remove();
            }
        }
    }

    public int size() {
        return map.size();
    }
}
