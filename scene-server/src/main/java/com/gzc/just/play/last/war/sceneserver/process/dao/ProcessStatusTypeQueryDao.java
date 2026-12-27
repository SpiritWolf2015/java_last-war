package com.gzc.just.play.last.war.sceneserver.process.dao;

import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.sceneserver.effect.StatusType;

/**
 * StatusType 跨族 pojo 访问的 dao 具名入口（pojo 由 dao 独占）。
 */
public class ProcessStatusTypeQueryDao implements ProcessDao {

    @Inject
    public ProcessStatusTypeQueryDao() {
    }

    /** getDisplayName 的具名入口。 */
    public static String getDisplayName(StatusType pojo) {
        return pojo.getDisplayName();
    }

}
