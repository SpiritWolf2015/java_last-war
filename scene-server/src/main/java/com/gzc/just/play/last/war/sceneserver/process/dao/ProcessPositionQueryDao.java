package com.gzc.just.play.last.war.sceneserver.process.dao;

import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;

/**
 * Position 跨族 pojo 访问的 dao 具名入口（pojo 由 dao 独占）。
 */
public final class ProcessPositionQueryDao implements ProcessDao {

    @Inject
    public ProcessPositionQueryDao() {
    }

    /** queryX 的具名入口。 */
    public double queryX(Position pojo) {
        return pojo.getX();
    }

    /** queryY 的具名入口。 */
    public double queryY(Position pojo) {
        return pojo.getY();
    }

    /** queryZ 的具名入口。 */
    public double queryZ(Position pojo) {
        return pojo.getZ();
    }

}
