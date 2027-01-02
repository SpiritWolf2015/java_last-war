package com.gzc.just.play.last.war.sceneserver.process.dao;

import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObject;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;

/**
 * GameObject 跨族 pojo 访问的 dao 具名入口（pojo 由 dao 独占）。
 */
public final class ProcessGameObjectQueryDao implements ProcessDao {

    @Inject
    public ProcessGameObjectQueryDao() {
    }

    /** queryPosX 的具名入口。 */
    public double queryPosX(GameObject pojo) {
        return pojo.getPosX();
    }

    /** queryPosY 的具名入口。 */
    public double queryPosY(GameObject pojo) {
        return pojo.getPosY();
    }

    /** queryPosZ 的具名入口。 */
    public double queryPosZ(GameObject pojo) {
        return pojo.getPosZ();
    }

    /** queryDirectionX 的具名入口。 */
    public float queryDirectionX(GameObject pojo) {
        return pojo.getDirectionX();
    }

    /** queryDirectionY 的具名入口。 */
    public float queryDirectionY(GameObject pojo) {
        return pojo.getDirectionY();
    }

    /** queryDirectionZ 的具名入口。 */
    public float queryDirectionZ(GameObject pojo) {
        return pojo.getDirectionZ();
    }

    /** queryObjectId 的具名入口。 */
    public long queryObjectId(GameObject pojo) {
        return pojo.getObjectId();
    }

    /** queryObjectType 的具名入口。 */
    public GameObjectType queryObjectType(GameObject pojo) {
        return pojo.getObjectType();
    }

    /** queryCamp 的具名入口。 */
    public GameObjectCamp queryCamp(GameObject pojo) {
        return pojo.getCamp();
    }

    /** queryActive 的具名入口。 */
    public boolean queryActive(GameObject pojo) {
        return pojo.isActive();
    }

    /** queryDestroyed 的具名入口。 */
    public boolean queryDestroyed(GameObject pojo) {
        return pojo.isDestroyed();
    }
}
