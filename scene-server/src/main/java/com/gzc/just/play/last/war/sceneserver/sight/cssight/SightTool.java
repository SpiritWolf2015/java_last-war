package com.gzc.just.play.last.war.sceneserver.sight.cssight;

/**
 * 视野工具类（对应 C++ {@code CSSightTool}）。
 * <p>
 * 提供视野坐标与网格单元格的转换方法。
 */
public class SightTool {

    /**
     * 视野单元格大小（对应 C++ {@code c_SightCellSize = 200}）。
     */
    public static final int SIGHT_CELL_SIZE = 200;

    /**
     * 将 (x, y) 坐标编码为 {@code long}（对应 C++ {@code CSSightTool::GetSightCellValue(x, y)}）。
     * <p>
     * 实现：{@code (x << 16) + y}
     *
     * @param x X 坐标（范围：0 ~ 65535）
     * @param y Y 坐标（范围：0 ~ 65535）
     * @return 编码后的单元格值
     */
    public static long getSightCellValue(int x, int y) {
        return ((long) x << 16) + y;
    }

    /**
     * 将坐标值转换为视野单元格坐标（对应 C++ {@code CSSightTool::GetSightPos(value)}）。
     * <p>
     * 实现：{@code value / SIGHT_CELL_SIZE}
     *
     * @param value 坐标值
     * @return 单元格坐标
     */
    public static int getSightPos(float value) {
        return (int) (value / SIGHT_CELL_SIZE);
    }
}
