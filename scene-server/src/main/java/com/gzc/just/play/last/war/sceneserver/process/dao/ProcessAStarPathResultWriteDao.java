package com.gzc.just.play.last.war.sceneserver.process.dao;

import java.util.List;
import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.sceneserver.move.astar.AStarPathResult;
import com.gzc.just.play.last.war.sceneserver.move.astar.Cell;

/**
 * AStarPathResult 跨族 pojo 的 dao 具名创建入口（pojo 由 dao 独占）。
 */
public class ProcessAStarPathResultWriteDao implements ProcessDao {

    @Inject
    public ProcessAStarPathResultWriteDao() {
    }

    /** 按寻路结果创建值对象。 */
    public static AStarPathResult create(boolean success, List<Cell> path, int expandedNodes) {
        return new AStarPathResult(success, path, expandedNodes);
    }
}
