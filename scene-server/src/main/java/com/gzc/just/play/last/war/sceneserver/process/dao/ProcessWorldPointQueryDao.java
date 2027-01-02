package com.gzc.just.play.last.war.sceneserver.process.dao;

import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.sceneserver.move.astar.WorldPoint;

/**
 * WorldPoint 跨族 pojo 访问的 dao 具名入口（pojo 由 dao 独占）。
 */
public final class ProcessWorldPointQueryDao implements ProcessDao {

    @Inject
    public ProcessWorldPointQueryDao() {
    }

    /** queryX 的具名入口。 */
    public double queryX(WorldPoint pojo) {
        return pojo.x();
    }

    /** queryZ 的具名入口。 */
    public double queryZ(WorldPoint pojo) {
        return pojo.z();
    }

}
