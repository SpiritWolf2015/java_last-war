package com.gzc.just.play.last.war.sceneserver.process.dao;

import java.util.List;
import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.sceneserver.move.astar.AStarPathResult;
import com.gzc.just.play.last.war.sceneserver.move.astar.Cell;

/**
 * AStarPathResult 跨族 pojo 访问的 dao 具名入口（pojo 由 dao 独占）。
 */
public class ProcessAStarPathResultQueryDao implements ProcessDao {

    @Inject
    public ProcessAStarPathResultQueryDao() {
    }

    /** isSuccess 的具名入口。 */
    public static boolean isSuccess(AStarPathResult pojo) {
        return pojo.isSuccess();
    }

    /** getPath 的具名入口。 */
    public static List<Cell> getPath(AStarPathResult pojo) {
        return pojo.getPath();
    }

}
