package com.gzc.just.play.last.war.sceneserver.move.astar;

import java.util.Map;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * 地图静态阻挡数据的不可变快照：启动期一次性构建，运行期只读。
 *
 * <p>构造时即发布 {@link Map#copyOf} 的不可变映射，SHALL NOT 暴露可写入口，
 * 因此不需要锁或并发容器即可被多条战斗线程共享。
 */
public class NavMapSnapshot implements InBattlePojo {

    private final Map<Integer, GridNavMap> byMapId;

    /**
     * @param byMapId 按 mapId 索引的地图数据
     */
    public NavMapSnapshot(Map<Integer, GridNavMap> byMapId) {
        this.byMapId = Map.copyOf(byMapId);
    }

    /**
     * 查询地图数据。
     *
     * @param mapId 地图 ID
     * @return 对应地图，未加载时返回 null
     */
    public GridNavMap get(int mapId) {
        return byMapId.get(mapId);
    }

    /**
     * 查询已加载地图数量。
     *
     * @return 地图数量
     */
    public int size() {
        return byMapId.size();
    }
}
