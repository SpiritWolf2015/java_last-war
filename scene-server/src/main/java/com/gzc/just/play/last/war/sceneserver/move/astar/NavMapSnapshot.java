package com.gzc.just.play.last.war.sceneserver.move.astar;

import java.util.Map;

import com.google.common.collect.ImmutableMap;
import lombok.Getter;

import com.gzc.just.play.last.war.common.layer.process.ProcessPojo;

/**
 * 地图静态阻挡数据的不可变快照：启动期一次性构建，运行期只读。
 *
 * <p>构造时即发布 {@link ImmutableMap#copyOf} 的不可变映射，SHALL NOT 暴露可写入口，
 * 因此不需要锁或并发容器即可被多条战斗线程共享。查询见 {@link NavMapSnapshotUtils}。
 */
@Getter
public class NavMapSnapshot implements ProcessPojo {

    private final ImmutableMap<Integer, GridNavMap> byMapId;

    /**
     * @param byMapId 按 mapId 索引的地图数据
     */
    public NavMapSnapshot(Map<Integer, GridNavMap> byMapId) {
        this.byMapId = ImmutableMap.copyOf(byMapId);
    }

}
