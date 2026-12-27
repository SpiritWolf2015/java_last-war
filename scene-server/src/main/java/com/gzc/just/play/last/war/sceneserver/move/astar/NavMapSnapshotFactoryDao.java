package com.gzc.just.play.last.war.sceneserver.move.astar;

import java.util.Map;
import javax.inject.Inject;

import com.google.common.collect.ImmutableMap;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;

/**
 * 导航图快照构造入口（dao 独占 pojo 所有权）。
 */
public class NavMapSnapshotFactoryDao implements ProcessDao {

    @Inject
    public NavMapSnapshotFactoryDao() {
    }

    /** 发布导航图只读快照；dao 内部构造并持有 pojo，上层只拿不可变容器。 */
    public static ImmutableMap<Integer, GridNavMap> queryByMapId(Map<Integer, GridNavMap> byMapId) {
        return new NavMapSnapshot(byMapId).getByMapId();
    }

}
