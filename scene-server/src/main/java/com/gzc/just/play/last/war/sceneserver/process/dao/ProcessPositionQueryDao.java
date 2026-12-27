package com.gzc.just.play.last.war.sceneserver.process.dao;

import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;

/**
 * Position 跨族 pojo 访问的 dao 具名入口（pojo 由 dao 独占）。
 */
public class ProcessPositionQueryDao implements ProcessDao {

    @Inject
    public ProcessPositionQueryDao() {
    }

    /** getX 的具名入口。 */
    public static double getX(Position pojo) {
        return pojo.getX();
    }

    /** getY 的具名入口。 */
    public static double getY(Position pojo) {
        return pojo.getY();
    }

    /** getZ 的具名入口。 */
    public static double getZ(Position pojo) {
        return pojo.getZ();
    }

}
