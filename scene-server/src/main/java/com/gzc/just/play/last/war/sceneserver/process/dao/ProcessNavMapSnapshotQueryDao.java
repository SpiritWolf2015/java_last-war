package com.gzc.just.play.last.war.sceneserver.process.dao;

import javax.inject.Inject;

import com.google.common.collect.ImmutableMap;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.move.astar.NavMapSnapshot;

/**
 * NavMapSnapshot 跨族 pojo 访问的 dao 具名入口（pojo 由 dao 独占）。
 */
public class ProcessNavMapSnapshotQueryDao implements ProcessDao {

    @Inject
    public ProcessNavMapSnapshotQueryDao() {
    }

    /** getByMapId 的具名入口。 */
    public static ImmutableMap<Integer, GridNavMap> getByMapId(NavMapSnapshot pojo) {
        return pojo.getByMapId();
    }

}
