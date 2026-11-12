package com.gzc.just.play.last.war.sceneserver.battle.move;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.move.astar.AStarPathResult;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;

/**
 * MoveTar 路径缓存：仅在“无动态阻挡”的情况下复用路径。
 *
 * <p>每场战斗各持一份，由 {@link BattleScope} 标注；缓存只被该战斗 owner 线程访问，
 * 因此使用普通 {@link HashMap} / {@link LinkedHashMap}，SHALL NOT 加锁或使用并发容器。
 */
@BattleScope
public class BattlePathCacheService implements InBattleService {

    private static final int PATH_CACHE_MAX_ENTRIES_PER_MAP = 2048;

    /** 按地图网格共享的路径缓存；同一场战斗内 owner 线程独占读写。 */
    private final Map<GridNavMap, LruPathCache> pathCaches = new HashMap<>();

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

        private final LinkedHashMap<Long, List<AStarPathResult.Cell>> map;

        private LruPathCache(int maxEntries) {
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
}
