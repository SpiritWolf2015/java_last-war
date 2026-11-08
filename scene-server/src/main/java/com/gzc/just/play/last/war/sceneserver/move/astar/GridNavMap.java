package com.gzc.just.play.last.war.sceneserver.move.astar;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;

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
 */
public final class GridNavMap implements InBattleDao {

    private final double originX;

    private final double originZ;

    private final double cellSize;

    private final int width;

    private final int height;

    /** 静态阻挡：true 表示该格不可走。下标 = y * width + x。 */
    private final boolean[] staticBlocked;

    /** 三角静态阻挡方向（C++ ETriDir 的等价物）。下标 = y * width + x。 */
    private final TriBlockDir[] staticTriBlocks;

    /** 预计算：该格子的中心点是否落在 tri-block 阻挡三角内。 */
    private final boolean[] triCenterBlocked;

    public GridNavMap(double originX,
        double originZ,
        double cellSize,
        int width,
        int height,
        boolean[] staticBlocked,
        TriBlockDir[] staticTriBlocks) {
        if (cellSize <= 0) {
            throw new IllegalArgumentException("cellSize must be > 0");
        }
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("width/height must be > 0");
        }
        if (staticBlocked != null && staticBlocked.length != width * height) {
            throw new IllegalArgumentException("staticBlocked length mismatch, expect=" + (width * height));
        }
        if (staticTriBlocks != null && staticTriBlocks.length != width * height) {
            throw new IllegalArgumentException("staticTriBlocks length mismatch, expect=" + (width * height));
        }
        this.originX = originX;
        this.originZ = originZ;
        this.cellSize = cellSize;
        this.width = width;
        this.height = height;
        this.staticBlocked = staticBlocked;
        this.staticTriBlocks = staticTriBlocks;

        if (staticTriBlocks != null) {
            this.triCenterBlocked = new boolean[width * height];
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int idx = y * width + x;
                    TriBlockDir dir = staticTriBlocks[idx];
                    if (dir == null || dir == TriBlockDir.NONE) {
                        continue;
                    }
                    double cx = cellCenterX(x);
                    double cz = cellCenterZ(y);
                    this.triCenterBlocked[idx] = isPointInTriBlockedTriangle(x, y, dir, cx, cz);
                }
            }
        } else {
            this.triCenterBlocked = null;
        }
    }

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

    /**
     * 创建一个兜底的 battle 网格：原点 {@code (0,0)}、cellSize=100、300x200 格，
     * 世界范围 {@code [0, 30000) x [0, 20000)}。
     * <p>
     * 尺寸必须与 C++ 地图同规模：英雄出生点来自 {@code SS_HeroBirthConfig.xml}
     * （mapId 1001 的泉水点是 {@code 7069,5971,10018} / {@code 23263,5971,9949}），
     * 早先的 {@code [-2000,2000)} 兜底会把这些真实坐标全部判成越界，
     * 进而让 {@code GameUnit} 的起步预检一律失败、英雄原地踏步。
     * <p>
     * 该兜底网格不包含任何静态阻挡（{@code staticBlocked = null}）——没有地图数据时按“不阻挡”处理，
     * 但越界坐标仍按 C++ 语义视为阻挡。
     */
    public static GridNavMap createDefaultBattleMap() {
        return new GridNavMap(0.0, 0.0, FALLBACK_CELL_SIZE, FALLBACK_CELL_NUM_X, FALLBACK_CELL_NUM_Z, null, null);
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
        if (staticBlocked != null && staticBlocked[idx]) {
            return true;
        }
        // tri-block 近似：中心点落在三角阻挡区域内则视为不可走。
        if (triCenterBlocked != null && triCenterBlocked[idx]) {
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
        return staticBlocked[y * width + x];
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
        if (staticBlocked != null && staticBlocked[idx]) {
            return true;
        }

        if (staticTriBlocks != null) {
            TriBlockDir dir = staticTriBlocks[idx];
            if (dir != null && dir != TriBlockDir.NONE) {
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
        TriBlockDir d = staticTriBlocks[y * width + x];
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

        return switch (dir) {
            case RIGHT_BELOW -> (worldX - left) + (worldZ - bottom) < cellSize;
            case RIGHT_UP -> (worldX - left) + (bottom + cellSize - worldZ) < cellSize;
            case LEFT_BELOW -> (left + cellSize - worldX) + (worldZ - bottom) < cellSize;
            case LEFT_UP -> (left + cellSize - worldX) + (bottom + cellSize - worldZ) < cellSize;
            default -> false;
        };
    }
}
