package com.gzc.just.play.last.war.sceneserver.move.astar;

import java.util.HashMap;
import java.util.Map;
import javax.inject.Inject;
import javax.inject.Singleton;

import com.google.common.collect.ImmutableMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;

/**
 * 导航网格管理器：启动期预加载全部 C++ .map 静态阻挡，并发布不可变快照。
 *
 * <p>运行期只读，SHALL NOT 按需写入缓存：地图数据与具体战斗无关，
 * 以 {@link NavMapSnapshot} 的不可变映射在启动期一次性发布后共享给各战斗线程。
 */
@Singleton
public class NavMapManager implements ProcessService, NavMapLookup {

        private static final Logger LOGGER = LoggerFactory.getLogger(NavMapManager.class);

    private final MapFileNavMapLoader loader;

    private final ImmutableMap<Integer, GridNavMap> byMapId;

    private final GridNavMap defaultMap;
    private final NavMapSnapshotFactoryDao navMapSnapshotFactoryDao;

    /**
     * 构造期即完成全部地图加载，发布不可变快照。
     *
     * @param loader 按 mapId 加载地图文件的具名承载者
     * @param factory 兜底网格工厂
     */
    @Inject
    public NavMapManager(MapFileNavMapLoader loader, GridNavMapFactory factory,
            NavMapSnapshotFactoryDao navMapSnapshotFactoryDao) {
        this.loader = loader;
        this.navMapSnapshotFactoryDao = navMapSnapshotFactoryDao;
        Map<Integer, GridNavMap> loaded = new HashMap<>();
        for (Integer mapId : loader.listAvailableMapIds()) {
            GridNavMap map = loader.tryLoad(mapId);
            if (map != null) {
                loaded.put(mapId, map);
                LOGGER.info("Loaded nav map: mapId={}, size={}x{}, cellSize={}", mapId, map.getWidth(),
                    map.getHeight(), map.getCellSize());
            } else {
                LOGGER.warn("Failed to load nav map for mapId={} at startup, requests will use fallback map", mapId);
            }
        }
        if (loaded.isEmpty()) {
            LOGGER.warn("No nav map files found at startup, all requests will use fallback empty map. " +
                "Set -Dlastwar.map.dir or env LASTWAR_MAP_DIR to the C++ Map directory for real terrain.");
        }
        this.byMapId = navMapSnapshotFactoryDao.queryByMapId(loaded);
        this.defaultMap = factory.createDefaultBattleMap();
        LOGGER.info("Nav map startup load finished: {} maps", byMapId.size());
    }

    /**
     * 查询地图静态阻挡数据。
     *
     * @param mapId 地图 ID，非正数或 null 表示使用兜底空地图
     * @return 已加载的地图，未加载时返回兜底空地图
     */
    public GridNavMap getNavMap(Integer mapId) {
        int id = (mapId == null) ? 0 : mapId;
        GridNavMap map = byMapId.get(id);
        return map != null ? map : defaultMap;
    }
}
