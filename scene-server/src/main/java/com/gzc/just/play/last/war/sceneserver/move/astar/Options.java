package com.gzc.just.play.last.war.sceneserver.move.astar;

/** Options（自 AStarPathFinder 拆分出的顶层类型）。 */
public final class Options {
    /** 最大展开节点数（防止极端情况卡死 battle 线程）。 */
    public int maxExpandedNodes = 3000;

    /** 最大 open 表大小（对齐 C++ c_maxLength 的思想）。 */
    public int maxOpenSize = 200;

    /** 最大路径长度（格子点个数）。 */
    public int maxPathLength = 120;

    /** ifToTarget=false 时，允许与目标的曼哈顿距离阈值。 */
    public int nearTargetManhattanDist = 2;

    public Options() {
    }
}
