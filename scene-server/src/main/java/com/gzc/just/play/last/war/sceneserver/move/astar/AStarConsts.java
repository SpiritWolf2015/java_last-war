package com.gzc.just.play.last.war.sceneserver.move.astar;

/** AStarConsts 常量：由四层架构类迁出（规则 4.1.2 J1），值与 C++ 对齐注释逐字保留。 */
public final class AStarConsts {

    /**
     * 兜底网格的格子边长：对齐 C++ {@code c_n32CellSize = 100}（FBAll_Const.h:92）。
     */
    public static final double FALLBACK_CELL_SIZE = 100.0;

    /**
     * 兜底网格的格数：对齐 C++ {@code CSBattleMgr/Map/1001.map} 的 300 x 200 格，
     * 即世界范围 {@code [0, 30000) x [0, 20000)}。
     */
    public static final int FALLBACK_CELL_NUM_X = 300;

    public static final int FALLBACK_CELL_NUM_Z = 200;

    /** 兜底网格的原点与世界范围（{@code origin + cellNum * cellSize}）。 */
    public static final double FALLBACK_ORIGIN_X = 0.0;

    public static final double FALLBACK_ORIGIN_Z = 0.0;

    public static final double FALLBACK_WORLD_MAX_X = FALLBACK_ORIGIN_X + FALLBACK_CELL_NUM_X * FALLBACK_CELL_SIZE;

    public static final double FALLBACK_WORLD_MAX_Z = FALLBACK_ORIGIN_Z + FALLBACK_CELL_NUM_Z * FALLBACK_CELL_SIZE;

    /** 对齐 C++ c_n32CellSize=100。 */
    public static final double DEFAULT_CELL_SIZE = 100.0;

    /** 对齐 C++：默认地图坐标以 (0,0) 为原点，格子索引按 x/z 正方向增长。 */
    public static final double DEFAULT_ORIGIN_X = 0.0;

    public static final double DEFAULT_ORIGIN_Z = 0.0;

    private AStarConsts() {
    }
}
