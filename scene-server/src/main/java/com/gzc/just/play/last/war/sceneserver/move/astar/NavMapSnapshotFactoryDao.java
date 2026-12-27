package com.gzc.just.play.last.war.sceneserver.move.astar;

import java.util.Map;
import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;

/**
 * 导航图快照构造入口（dao 独占 pojo 所有权）。
 */
public class NavMapSnapshotFactoryDao implements ProcessDao {

    @Inject
    public NavMapSnapshotFactoryDao() {
    }

    /** 构造导航图快照。 */
    public static NavMapSnapshot create(Map<Integer, GridNavMap> byMapId) {
        return new NavMapSnapshot(byMapId);
    }

}
