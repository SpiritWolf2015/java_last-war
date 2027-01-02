package com.gzc.just.play.last.war.sceneserver.process.dao;

import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;

/**
 * GameObjectCamp 跨族 pojo 访问的 dao 具名入口（pojo 由 dao 独占）。
 */
public final class ProcessGameObjectCampQueryDao implements ProcessDao {

    @Inject
    public ProcessGameObjectCampQueryDao() {
    }

    /** queryCode 的具名入口。 */
    public int queryCode(GameObjectCamp pojo) {
        return pojo.getCode();
    }
}
