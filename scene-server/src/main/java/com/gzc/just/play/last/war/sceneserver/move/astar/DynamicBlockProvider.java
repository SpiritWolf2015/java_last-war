package com.gzc.just.play.last.war.sceneserver.move.astar;

/** DynamicBlockProvider（自 AStarPathFinder 拆分出的顶层类型）。 */
public interface DynamicBlockProvider {
    /**
     * @return true 表示该格被动态阻挡占用，不可走。
     */
    boolean isBlocked(int x, int y);
}
