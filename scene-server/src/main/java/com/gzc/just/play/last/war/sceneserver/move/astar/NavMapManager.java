package com.gzc.just.play.last.war.sceneserver.move.astar;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;

/**
 * 导航网格管理器：按 mapId 缓存加载 C++ .map 静态阻挡，并构造 {@link GridNavMap}。
 */
@Component
public class NavMapManager implements InBattleService {

    private static final Logger LOGGER = LoggerFactory.getLogger(NavMapManager.class);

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
            LOGGER.info("Loaded nav map: mapId={}, size={}x{}, cellSize={}", mapId, m.getWidth(), m.getHeight(),
                m.getCellSize());
            return m;
        }

        if (missingLogged.add(mapId)) {
            LOGGER.warn("Nav map file not found or failed to load for mapId={}, fallback to default empty map. " +
                "Static blocking info is missing, movement will not be blocked by the map. " +
                "Set -Dlastwar.map.dir or env LASTWAR_MAP_DIR to the C++ Map directory for real terrain.", mapId);
        }
        return GridNavMap.createDefaultBattleMap();
    }
}
