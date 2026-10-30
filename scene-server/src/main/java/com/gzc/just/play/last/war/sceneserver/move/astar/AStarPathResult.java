package com.gzc.just.play.last.war.sceneserver.move.astar;

import java.util.List;

/**
 * A* 寻路结果。
 */
public final class AStarPathResult {

    private final boolean success;

    /**
     * 路径格子序列（包含起点与终点/终止点）。
     */
    private final List<Cell> path;

    private final int expandedNodes;

    public AStarPathResult(boolean success, List<Cell> path, int expandedNodes) {
        this.success = success;
        this.path = path;
        this.expandedNodes = expandedNodes;
    }

    public boolean isSuccess() {
        return success;
    }

    public List<Cell> getPath() {
        return path;
    }

    public int getExpandedNodes() {
        return expandedNodes;
    }

    public record Cell(int x, int y) {
    }
}
