package com.gzc.just.play.last.war.sceneserver.move.astar;

import java.util.ArrayList;
import java.util.List;

import com.google.common.collect.ImmutableList;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;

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
 * - C++ 的 TriBlock（半格/斜角静态阻挡）主要用于移动/碰撞阶段（`SSMoveMgr::IfStaticImpact`）。
 * - Java 当前阶段尚未实现“连续空间的静态碰撞检测”，为了避免寻路生成必撞路径，
 *   这里将 TriBlock 近似折算为“格子中心点不可走”。
 *
 * <p>本类是进程级只读快照：构造期把入参逐元素归一化并防御性拷贝成 JDK 不可变集合，
 * 发布后无写入路径，可被多条 battle actor 线程共享读取；SHALL NOT 用裸数组承载状态。
 */
public final class GridNavMap implements ProcessDao {

    private final double originX;

    private final double originZ;

    private final double cellSize;

    private final int width;

    private final int height;

    /** 静态阻挡：true 表示该格不可走。下标 = y * width + x。 */
    private final ImmutableList<Boolean> staticBlocked;

    /** 三角静态阻挡方向（C++ ETriDir 的等价物）。下标 = y * width + x。 */
    private final ImmutableList<TriBlockDir> staticTriBlocks;

    /** 预计算：该格子的中心点是否落在 tri-block 阻挡三角内。 */
    private final ImmutableList<Boolean> triCenterBlocked;

    public GridNavMap(double originX,
        double originZ,
        double cellSize,
        int width,
        int height,
        List<Boolean> staticBlocked,
        List<TriBlockDir> staticTriBlocks) {
        if (cellSize <= 0) {
            throw new IllegalArgumentException("cellSize must be > 0");
        }
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("width/height must be > 0");
        }
        if (staticBlocked != null && staticBlocked.size() != width * height) {
            throw new IllegalArgumentException("staticBlocked length mismatch, expect=" + (width * height));
        }
        if (staticTriBlocks != null && staticTriBlocks.size() != width * height) {
            throw new IllegalArgumentException("staticTriBlocks length mismatch, expect=" + (width * height));
        }
        this.originX = originX;
        this.originZ = originZ;
        this.cellSize = cellSize;
        this.width = width;
        this.height = height;
        this.staticBlocked = immutableBooleans(staticBlocked);
        this.staticTriBlocks = immutableTriBlocks(staticTriBlocks);

        if (staticTriBlocks != null) {
            List<Boolean> centers = new ArrayList<>(width * height);
            for (int i = 0; i < width * height; i++) {
                centers.add(Boolean.FALSE);
            }
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int idx = y * width + x;
                    TriBlockDir dir = this.staticTriBlocks.get(idx);
                    if (dir == TriBlockDir.NONE) {
                        continue;
                    }
                    double cx = cellCenterX(x);
                    double cz = cellCenterZ(y);
                    centers.set(idx, isPointInTriBlockedTriangle(x, y, dir, cx, cz));
                }
            }
            this.triCenterBlocked = ImmutableList.copyOf(centers);
        } else {
            this.triCenterBlocked = null;
        }
    }

    /** 构造期防御性拷贝：null 表示无阻挡，null 元素归一化为 false。 */
    private static ImmutableList<Boolean> immutableBooleans(List<Boolean> source) {
        if (source == null) {
            return null;
        }
        List<Boolean> normalized = new ArrayList<>(source.size());
        for (Boolean value : source) {
            normalized.add(Boolean.TRUE.equals(value));
        }
        return ImmutableList.copyOf(normalized);
    }

    /** 构造期防御性拷贝：null 表示无三角阻挡，null 元素归一化为 NONE。 */
    private static ImmutableList<TriBlockDir> immutableTriBlocks(List<TriBlockDir> source) {
        if (source == null) {
            return null;
        }
        List<TriBlockDir> normalized = new ArrayList<>(source.size());
        for (TriBlockDir dir : source) {
            normalized.add(dir != null ? dir : TriBlockDir.NONE);
        }
        return ImmutableList.copyOf(normalized);
    }

    public double getOriginX() {
        return originX;
    }

    public double getOriginZ() {
        return originZ;
    }

    /** 世界坐标上界（不含）：移动边界 SHALL 取自地图本身，而不是写死的常量。 */
    public double getMaxWorldX() {
        return originX + width * cellSize;
    }

    public double getMaxWorldZ() {
        return originZ + height * cellSize;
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
        int idx = y * width + x;
        if (staticBlocked != null && staticBlocked.get(idx)) {
            return true;
        }
        // tri-block 近似：中心点落在三角阻挡区域内则视为不可走。
        if (triCenterBlocked != null && triCenterBlocked.get(idx)) {
            return true;
        }
        return false;
    }

    /**
     * 判断该格子是否为“整格静态阻挡”（只看方块阻挡，不包含 tri-block）。
     * <p>
     * 用途：GetAroundFreePos/ResetPos 在 tri-block 精确判定时，需要区分“整格不可走”与“半格不可走”。
     */
    public boolean isSquareBlocked(int x, int y) {
        if (!isInside(x, y)) {
            return true;
        }
        if (staticBlocked == null) {
            return false;
        }
        return staticBlocked.get(y * width + x);
    }

    /**
     * 静态阻挡判定（世界坐标点）：
     * - 整格静态阻挡：直接阻挡
     * - tri-block：按点是否落在阻挡三角内判定（用于移动/ResetPos 的精确性）
     * <p>
     * 注意：该方法不做 clamp；越界点视为阻挡（与 C++ IfStaticImpact 的边界语义一致）。
     */
    public boolean isStaticBlockedAt(double worldX, double worldZ) {
        int cx = (int) Math.floor((worldX - originX) / cellSize);
        int cy = (int) Math.floor((worldZ - originZ) / cellSize);
        if (!isInside(cx, cy)) {
            return true;
        }

        int idx = cy * width + cx;
        if (staticBlocked != null && staticBlocked.get(idx)) {
            return true;
        }

        if (staticTriBlocks != null) {
            TriBlockDir dir = staticTriBlocks.get(idx);
            if (dir != TriBlockDir.NONE) {
                return isPointInTriBlockedTriangle(cx, cy, dir, worldX, worldZ);
            }
        }
        return false;
    }

    public TriBlockDir getStaticTriBlockDir(int x, int y) {
        if (!isInside(x, y)) {
            return TriBlockDir.NONE;
        }
        if (staticTriBlocks == null) {
            return TriBlockDir.NONE;
        }
        TriBlockDir d = staticTriBlocks.get(y * width + x);
        return d == null ? TriBlockDir.NONE : d;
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

    /**
     * 判断一个世界坐标点是否落在该格子的 TriBlock 阻挡三角内。
     * <p>
     * 复刻 C++ `SSMoveMgr::IfStaticImpact` 中对 4 个方向的判断不等式。
     */
    private boolean isPointInTriBlockedTriangle(int cellX, int cellY, TriBlockDir dir, double worldX, double worldZ) {
        double left = originX + cellX * cellSize;
        double bottom = originZ + cellY * cellSize;

        var switchKey = dir;
        if (switchKey == TriBlockDir.RIGHT_BELOW) {
            return (worldX - left) + (worldZ - bottom) < cellSize;
        } else if (switchKey == TriBlockDir.RIGHT_UP) {
            return (worldX - left) + (bottom + cellSize - worldZ) < cellSize;
        } else if (switchKey == TriBlockDir.LEFT_BELOW) {
            return (left + cellSize - worldX) + (worldZ - bottom) < cellSize;
        } else if (switchKey == TriBlockDir.LEFT_UP) {
            return (left + cellSize - worldX) + (bottom + cellSize - worldZ) < cellSize;
        }
        return false;
    }
}
