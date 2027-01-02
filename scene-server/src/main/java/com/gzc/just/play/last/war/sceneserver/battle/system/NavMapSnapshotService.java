package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.NavMapSnapshotQueryDao;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.move.astar.NavMapSnapshot;

/**
 * 地图静态阻挡快照的查询服务。
 *
 * <p>{@link NavMapSnapshot} 是纯数据载体，其只读查询按贫血化判据落在服务层。
 */
public class NavMapSnapshotService implements InBattleService {
    /** pojo 具名入口，由编译期图注入。 */
    private final NavMapSnapshotQueryDao navMapSnapshotQueryDao;

    public NavMapSnapshotService(NavMapSnapshotQueryDao navMapSnapshotQueryDao) {
        this.navMapSnapshotQueryDao = navMapSnapshotQueryDao;
    }

    /**
     * 按地图 ID 查询地图数据。
     *
     * @param snapshot 地图快照
     * @param mapId 地图 ID
     * @return 对应地图，未加载时返回 null
     */
    public GridNavMap get(NavMapSnapshot snapshot, int mapId) {
        return navMapSnapshotQueryDao.getByMapId(snapshot).get(mapId);
    }

    /**
     * 查询已加载地图数量。
     *
     * @param snapshot 地图快照
     * @return 地图数量
     */
    public int size(NavMapSnapshot snapshot) {
        return navMapSnapshotQueryDao.getByMapId(snapshot).size();
    }
}
