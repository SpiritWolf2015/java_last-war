package com.gzc.just.play.last.war.sceneserver.battle.move;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;

import com.gzc.just.play.last.war.sceneserver.move.astar.AStarPathResult;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;

/**
 * MoveTar 路径缓存：仅在“无动态阻挡”的情况下复用路径。
 */
@Service
public class BattlePathCacheService {

    private static final int PATH_CACHE_MAX_ENTRIES_PER_MAP = 2048;

    private final ConcurrentHashMap<GridNavMap, LruPathCache> pathCaches = new ConcurrentHashMap<>();

    public List<AStarPathResult.Cell> getPath(GridNavMap navMap,
                                              int startX,
                                              int startY,
                                              int targetX,
                                              int targetY,
                                              boolean ifToTarget) {
        if (navMap == null) {
            return null;
        }
        LruPathCache cache = pathCaches.get(navMap);
        if (cache == null) {
            return null;
        }
        return cache.get(packPathKey(startX, startY, targetX, targetY, ifToTarget));
    }

    public void cachePath(GridNavMap navMap,
                          int startX,
                          int startY,
                          int targetX,
                          int targetY,
                          boolean ifToTarget,
                          List<AStarPathResult.Cell> path) {
        if (navMap == null || path == null || path.isEmpty()) {
            return;
        }
        LruPathCache cache = pathCaches.computeIfAbsent(navMap, k -> new LruPathCache(PATH_CACHE_MAX_ENTRIES_PER_MAP));
        cache.put(packPathKey(startX, startY, targetX, targetY, ifToTarget), path);
    }

    int entryCount(GridNavMap navMap) {
        LruPathCache cache = pathCaches.get(navMap);
        return cache != null ? cache.size() : 0;
    }

    void clear() {
        pathCaches.clear();
    }

    private static long packPathKey(int sx, int sy, int tx, int ty, boolean ifToTarget) {
        long key = 0;
        key |= ((long) (sx & 0xffff)) << 48;
        key |= ((long) (sy & 0xffff)) << 32;
        key |= ((long) (tx & 0xffff)) << 17;
        key |= ((long) (ty & 0xffff)) << 1;
        key |= (ifToTarget ? 1L : 0L);
        return key;
    }

    private static final class LruPathCache {
        private final int maxEntries;
        private final java.util.LinkedHashMap<Long, List<AStarPathResult.Cell>> map;

        private LruPathCache(int maxEntries) {
            this.maxEntries = Math.max(16, maxEntries);
            this.map = new java.util.LinkedHashMap<>(256, 0.75f, true);
        }

        public synchronized List<AStarPathResult.Cell> get(long key) {
            return map.get(key);
        }

        public synchronized void put(long key, List<AStarPathResult.Cell> path) {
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

        public synchronized int size() {
            return map.size();
        }
    }
}
