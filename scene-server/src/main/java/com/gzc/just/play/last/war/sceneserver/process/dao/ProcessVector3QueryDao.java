package com.gzc.just.play.last.war.sceneserver.process.dao;

import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;

/**
 * Vector3 跨族 pojo 访问的 dao 具名入口（pojo 由 dao 独占）。
 */
public class ProcessVector3QueryDao implements ProcessDao {

    @Inject
    public ProcessVector3QueryDao() {
    }

    /** getX 的具名入口。 */
    public static double getX(Vector3 pojo) {
        return pojo.getX();
    }

    /** getY 的具名入口。 */
    public static double getY(Vector3 pojo) {
        return pojo.getY();
    }

    /** getZ 的具名入口。 */
    public static double getZ(Vector3 pojo) {
        return pojo.getZ();
    }

}
