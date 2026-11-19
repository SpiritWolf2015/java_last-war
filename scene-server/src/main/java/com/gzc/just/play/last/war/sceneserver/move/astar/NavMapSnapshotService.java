package com.gzc.just.play.last.war.sceneserver.move.astar;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;

/**
 * 地图静态阻挡快照的查询服务。
 *
 * <p>{@link NavMapSnapshot} 是纯数据载体，其只读查询按贫血化判据落在服务层。
 */
public final class NavMapSnapshotService implements InBattleService {

    private NavMapSnapshotService() {
    }

    /**
     * 按地图 ID 查询地图数据。
     *
     * @param snapshot 地图快照
     * @param mapId 地图 ID
     * @return 对应地图，未加载时返回 null
     */
    public static GridNavMap get(NavMapSnapshot snapshot, int mapId) {
        return snapshot.getByMapId().get(mapId);
    }

    /**
     * 查询已加载地图数量。
     *
     * @param snapshot 地图快照
     * @return 地图数量
     */
    public static int size(NavMapSnapshot snapshot) {
        return snapshot.getByMapId().size();
    }
}
