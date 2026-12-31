package com.gzc.just.play.last.war.sceneserver.process.dao;

import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.sceneserver.move.astar.WorldPoint;

/**
 * WorldPoint 跨族 pojo 的 dao 具名创建入口（pojo 由 dao 独占）。
 */
public class ProcessWorldPointWriteDao implements ProcessDao {

    @Inject
    public ProcessWorldPointWriteDao() {
    }

    /** 按坐标创建值对象。 */
    public static WorldPoint create(double x, double z) {
        return new WorldPoint(x, z);
    }
}
