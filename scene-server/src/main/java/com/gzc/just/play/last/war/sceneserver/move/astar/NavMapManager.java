package com.gzc.just.play.last.war.sceneserver.move.astar;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 导航网格管理器：按 mapId 缓存加载 C++ .map 静态阻挡，并构造 {@link GridNavMap}。
 */
@Component
public class NavMapManager {

    private static final Logger log = LoggerFactory.getLogger(NavMapManager.class);

    private final MapFileNavMapLoader loader = new MapFileNavMapLoader();

    private final ConcurrentHashMap<Integer, GridNavMap> cache = new ConcurrentHashMap<>();
    private final Set<Integer> missingLogged = ConcurrentHashMap.newKeySet();

    public GridNavMap getNavMap(Integer mapId) {
        int id = (mapId == null) ? 0 : mapId;
        return cache.computeIfAbsent(id, this::loadOrDefault);
    }

    private GridNavMap loadOrDefault(int mapId) {
        if (mapId <= 0) {
            return GridNavMap.createDefaultBattleMap();
        }

        GridNavMap m = loader.tryLoad(mapId);
        if (m != null) {
            log.info("Loaded nav map: mapId={}, size={}x{}, cellSize={}", mapId, m.getWidth(), m.getHeight(), m.getCellSize());
            return m;
        }

        if (missingLogged.add(mapId)) {
            log.warn("Nav map file not found or failed to load for mapId={}, fallback to default empty map. " +
                    "静态阻挡信息缺失，移动不会被地图阻挡；" +
                    "如需要真实地形请设 -Dlastwar.map.dir 或 env LASTWAR_MAP_DIR 指向 C++ Map 目录。", mapId);
        }
        return GridNavMap.createDefaultBattleMap();
    }
}
