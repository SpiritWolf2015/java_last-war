package com.gzc.just.play.last.war.sceneserver.process.dao;

import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObject;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;

/**
 * GameObject 跨族 pojo 访问的 dao 具名入口（pojo 由 dao 独占）。
 */
public class ProcessGameObjectQueryDao implements ProcessDao {

    @Inject
    public ProcessGameObjectQueryDao() {
    }

    /** getPosX 的具名入口。 */
    public static double getPosX(GameObject pojo) {
        return pojo.getPosX();
    }

    /** getPosY 的具名入口。 */
    public static double getPosY(GameObject pojo) {
        return pojo.getPosY();
    }

    /** getPosZ 的具名入口。 */
    public static double getPosZ(GameObject pojo) {
        return pojo.getPosZ();
    }

    /** getDirectionX 的具名入口。 */
    public static float getDirectionX(GameObject pojo) {
        return pojo.getDirectionX();
    }

    /** getDirectionY 的具名入口。 */
    public static float getDirectionY(GameObject pojo) {
        return pojo.getDirectionY();
    }

    /** getDirectionZ 的具名入口。 */
    public static float getDirectionZ(GameObject pojo) {
        return pojo.getDirectionZ();
    }

    /** getObjectId 的具名入口。 */
    public static long getObjectId(GameObject pojo) {
        return pojo.getObjectId();
    }

    /** getObjectType 的具名入口。 */
    public static GameObjectType getObjectType(GameObject pojo) {
        return pojo.getObjectType();
    }

    /** getCamp 的具名入口。 */
    public static GameObjectCamp getCamp(GameObject pojo) {
        return pojo.getCamp();
    }

    /** isActive 的具名入口。 */
    public static boolean isActive(GameObject pojo) {
        return pojo.isActive();
    }

    /** isDestroyed 的具名入口。 */
    public static boolean isDestroyed(GameObject pojo) {
        return pojo.isDestroyed();
    }
}
