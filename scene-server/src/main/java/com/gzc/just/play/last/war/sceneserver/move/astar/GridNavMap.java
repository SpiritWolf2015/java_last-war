package com.gzc.just.play.last.war.sceneserver.move.astar;

/**
 * 简单的 2D 网格导航地图。
 * <p>
 * 该类只负责：
 * <ul>
 *   <li>世界坐标 <-> 格子坐标转换（x,z 平面）</li>
 *   <li>静态阻挡（格子级）查询</li>
 * </ul>
 *
 * 说明：
 * - C++ 的静态三角阻挡（半格/斜角）目前先预留接口，后续可扩展。
 */
public final class GridNavMap {

    private final double originX;
    private final double originZ;
    private final double cellSize;

    private final int width;
    private final int height;

    /** 静态阻挡：true 表示该格不可走。下标 = y * width + x。 */
    private final boolean[] staticBlocked;

    public GridNavMap(double originX, double originZ, double cellSize, int width, int height, boolean[] staticBlocked) {
        if (cellSize <= 0) {
            throw new IllegalArgumentException("cellSize must be > 0");
        }
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("width/height must be > 0");
        }
        if (staticBlocked != null && staticBlocked.length != width * height) {
            throw new IllegalArgumentException("staticBlocked length mismatch, expect=" + (width * height));
        }
        this.originX = originX;
        this.originZ = originZ;
        this.cellSize = cellSize;
        this.width = width;
        this.height = height;
        this.staticBlocked = staticBlocked;
    }

    /**
     * 创建一个默认的 battle 网格：范围 [-2000, 2000)（对齐当前 Java 的基础边界常量），cellSize=1。
     * <p>
     * 注意：该默认网格不包含任何静态阻挡，后续需要由地图加载阶段注入。
     */
    public static GridNavMap createDefaultBattleMap() {
        double min = -2000.0;
        double max = 2000.0;
        double cell = 1.0;
        int w = (int) Math.ceil((max - min) / cell);
        int h = (int) Math.ceil((max - min) / cell);
        return new GridNavMap(min, min, cell, w, h, null);
    }

    public double getOriginX() {
        return originX;
    }

    public double getOriginZ() {
        return originZ;
    }

    public double getCellSize() {
        return cellSize;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public boolean isInside(int x, int y) {
        return x >= 0 && x < width && y >= 0 && y < height;
    }

    public boolean isStaticBlocked(int x, int y) {
        if (!isInside(x, y)) {
            return true;
        }
        if (staticBlocked == null) {
            return false;
        }
        return staticBlocked[y * width + x];
    }

    public int toCellX(double worldX) {
        int x = (int) Math.floor((worldX - originX) / cellSize);
        if (x < 0) {
            return 0;
        }
        if (x >= width) {
            return width - 1;
        }
        return x;
    }

    public int toCellY(double worldZ) {
        int y = (int) Math.floor((worldZ - originZ) / cellSize);
        if (y < 0) {
            return 0;
        }
        if (y >= height) {
            return height - 1;
        }
        return y;
    }

    public double cellCenterX(int cellX) {
        return originX + (cellX + 0.5) * cellSize;
    }

    public double cellCenterZ(int cellY) {
        return originZ + (cellY + 0.5) * cellSize;
    }

    public int index(int x, int y) {
        return y * width + x;
    }
}
