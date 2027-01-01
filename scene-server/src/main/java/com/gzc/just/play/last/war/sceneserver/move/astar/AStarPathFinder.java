package com.gzc.just.play.last.war.sceneserver.move.astar;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.inject.Inject;

import com.google.common.collect.ImmutableList;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessAStarPathResultWriteDao;

/**
 * 轻量 A*（对齐 C++ SSAStar 的核心语义）：
 * - 8 邻接，直走代价 10，斜走代价 14
 * - 启发式 H 使用“对角距离”：mini*14 + (max-mini)*10
 * - 支持 ifToTarget=false：走到目标附近（manhattanDist<=2）即可成功
 * - 路径压缩：合并同方向节点，仅保留拐点+终点
 * - open 表：二叉堆
 *
 * 注意：
 * - 当前实现不做全图数组，使用按需 NodeMap（避免 4000x4000 级别网格的巨大数组开销）。
 * - 静态三角阻挡/半格规则后续可通过 hook 扩展。
 */
public final class AStarPathFinder implements ProcessService {

    private static final ImmutableList<Integer> NDX = ImmutableList.of(1, 0, -1, 0, 1, 1, -1, -1);

    private static final ImmutableList<Integer> NDY = ImmutableList.of(0, 1, 0, -1, 1, -1, 1, -1);

    private static final ImmutableList<Integer> NCOST = ImmutableList.of(10, 10, 10, 10, 14, 14, 14, 14);

    /** 寻路结果值对象的 dao 具名创建入口，由编译期图注入。 */
    private final ProcessAStarPathResultWriteDao pathResultWriteDao;

    /** 由编译期图构造，承接 A* 寻路算法。 */
    @Inject
    public AStarPathFinder(ProcessAStarPathResultWriteDao pathResultWriteDao) {
        this.pathResultWriteDao = pathResultWriteDao;
    }

    public AStarPathResult findPath(GridNavMap map,
        int startX, int startY,
        int targetX, int targetY,
        boolean ifToTarget,
        DynamicBlockProvider dynamic,
        Options options) {
        if (map == null) {
            return pathResultWriteDao.create(false, List.of(), 0);
        }
        if (options == null) {
            options = new Options();
        }
        if (dynamic == null) {
            dynamic = new NoDynamicBlockProvider();
        }

        if (!map.isInside(startX, startY) || !map.isInside(targetX, targetY)) {
            return pathResultWriteDao.create(false, List.of(), 0);
        }

        int sx = startX;
        int sy = startY;
        int tx = targetX;
        int ty = targetY;

        // 对齐 C++：起点/终点若不可走，尝试在附近 ring 内找最近可落点（避免“贴墙点/目标点落在阻挡格”直接失败）。
        if (isBlocked(map, dynamic, sx, sy)) {
            int[] near = findNearestFreeCell(map, dynamic, sx, sy, 6);
            if (near == null) {
                return pathResultWriteDao.create(false, List.of(), 0);
            }
            sx = near[0];
            sy = near[1];
        }

        if (isBlocked(map, dynamic, tx, ty)) {
            int[] near = findNearestFreeCell(map, dynamic, tx, ty, 6);
            if (near == null) {
                return pathResultWriteDao.create(false, List.of(), 0);
            }
            tx = near[0];
            ty = near[1];
        }

        NodeMap nodes = new NodeMap();
        BinaryHeap open = new BinaryHeap(options.maxOpenSize);

        Node start = nodes.getOrCreate(sx, sy);
        start.g = 0;
        start.h = heuristic(sx, sy, tx, ty);

        start.f = start.g + start.h;
        start.parent = null;
        start.closed = false;
        start.opened = true;
        open.push(start);

        int expanded = 0;
        Node found = null;

        while (!open.isEmpty()) {
            Node cur = open.popMin();
            cur.opened = false;
            cur.closed = true;

            expanded++;
            if (expanded > options.maxExpandedNodes) {
                break;
            }

            if (isGoal(cur.x, cur.y, tx, ty, ifToTarget, options.nearTargetManhattanDist)) {

                found = cur;
                break;
            }

            for (int i = 0; i < 8; i++) {
                int nx = cur.x + NDX.get(i);
                int ny = cur.y + NDY.get(i);
                if (!map.isInside(nx, ny)) {
                    continue;
                }

                if (!isStepAllowed(map, dynamic, cur.x, cur.y, nx, ny)) {
                    continue;
                }

                int ng = cur.g + NCOST.get(i);

                Node n = nodes.getOrCreate(nx, ny);
                if (n.closed) {
                    continue;
                }

                if (!n.opened) {
                    n.parent = cur;
                    n.g = ng;
                    n.h = heuristic(nx, ny, tx, ty);

                    n.f = n.g + n.h;
                    n.opened = true;
                    open.push(n);
                } else if (ng < n.g) {
                    // 更优路径，decrease-key
                    n.parent = cur;
                    n.g = ng;
                    n.f = n.g + n.h;
                    open.decreaseKey(n);
                }
            }
        }

        if (found == null) {
            return pathResultWriteDao.create(false, List.of(), expanded);
        }

        List<Cell> raw = reconstruct(found);
        if (raw.size() > options.maxPathLength) {
            // 对齐 C++ “单次搜索路径长度有限” 的保护策略
            return pathResultWriteDao.create(false, List.of(), expanded);
        }

        List<Cell> compressed = compress(raw);
        return pathResultWriteDao.create(true, compressed, expanded);
    }

    private boolean isGoal(int x, int y, int tx, int ty, boolean ifToTarget, int nearDist) {
        if (ifToTarget) {
            return x == tx && y == ty;
        }
        int md = Math.abs(x - tx) + Math.abs(y - ty);
        return md <= nearDist;
    }

    private int heuristic(int x, int y, int tx, int ty) {
        int dx = Math.abs(tx - x);
        int dy = Math.abs(ty - y);
        int mini = Math.min(dx, dy);
        int maxi = Math.max(dx, dy);
        return mini * 14 + (maxi - mini) * 10;
    }

    private boolean isBlocked(GridNavMap map, DynamicBlockProvider dynamic, int x, int y) {
        return map.isStaticBlocked(x, y) || dynamic.isBlocked(x, y);
    }

    /**
     * 在 base 周围寻找最近可走格。
     * <p>
     * 说明：对齐 C++ 的 GetAroundFreePos 思路（ring 搜索），避免起点/终点落在阻挡格导致寻路直接失败。
     */
    private int[] findNearestFreeCell(GridNavMap map, DynamicBlockProvider dynamic, int baseX, int baseY,
        int maxRadius) {
        if (map == null || dynamic == null) {
            return null;
        }
        if (!map.isInside(baseX, baseY)) {
            return null;
        }
        if (!isBlocked(map, dynamic, baseX, baseY)) {
            return new int[]{baseX, baseY};
        }

        int radius = Math.max(0, maxRadius);
        int bestX = -1;
        int bestY = -1;
        int bestD2 = Integer.MAX_VALUE;

        for (int r = 1; r <= radius; r++) {
            // ring：只遍历边界，避免 O(r^2) 扫全方块
            for (int dx = -r; dx <= r; dx++) {
                int x1 = baseX + dx;
                int y1 = baseY - r;
                int y2 = baseY + r;

                if (map.isInside(x1, y1) && !isBlocked(map, dynamic, x1, y1)) {
                    int d2 = dx * dx + r * r;
                    if (d2 < bestD2) {
                        bestD2 = d2;
                        bestX = x1;
                        bestY = y1;
                    }
                }

                if (map.isInside(x1, y2) && !isBlocked(map, dynamic, x1, y2)) {
                    int d2 = dx * dx + r * r;
                    if (d2 < bestD2) {
                        bestD2 = d2;
                        bestX = x1;
                        bestY = y2;
                    }
                }
            }

            for (int dy = -r + 1; dy <= r - 1; dy++) {
                int x1 = baseX - r;
                int x2 = baseX + r;
                int y1 = baseY + dy;

                if (map.isInside(x1, y1) && !isBlocked(map, dynamic, x1, y1)) {
                    int d2 = r * r + dy * dy;
                    if (d2 < bestD2) {
                        bestD2 = d2;
                        bestX = x1;
                        bestY = y1;
                    }
                }

                if (map.isInside(x2, y1) && !isBlocked(map, dynamic, x2, y1)) {
                    int d2 = r * r + dy * dy;
                    if (d2 < bestD2) {
                        bestD2 = d2;
                        bestX = x2;
                        bestY = y1;
                    }
                }
            }

            if (bestX >= 0) {
                return new int[]{bestX, bestY};
            }
        }

        return null;
    }

    private boolean isStepAllowed(GridNavMap map, DynamicBlockProvider dynamic,
        int fromX, int fromY, int toX, int toY) {
        if (isBlocked(map, dynamic, toX, toY)) {
            return false;
        }

        // 对角走法：避免“抄角”穿过两侧阻挡（相当于简化版三角阻挡规则）
        int dx = toX - fromX;
        int dy = toY - fromY;
        if (dx != 0 && dy != 0) {
            // 需要两条直邻居都可走
            if (isBlocked(map, dynamic, fromX + dx, fromY) || isBlocked(map, dynamic, fromX, fromY + dy)) {
                return false;
            }
        }
        return true;
    }

    private List<Cell> reconstruct(Node end) {
        ArrayList<Cell> list = new ArrayList<>();
        Node cur = end;
        while (cur != null) {
            list.add(new Cell(cur.x, cur.y));
            cur = cur.parent;
        }
        Collections.reverse(list);
        return list;
    }

    /**
     * 路径压缩：合并同方向节点，仅保留拐点与终点。
     */
    private List<Cell> compress(List<Cell> path) {
        if (path == null || path.size() <= 2) {
            return path != null ? path : List.of();
        }

        ArrayList<Cell> out = new ArrayList<>();
        out.add(path.get(0));

        int pdx = path.get(1).x() - path.get(0).x();
        int pdy = path.get(1).y() - path.get(0).y();
        pdx = Integer.compare(pdx, 0);
        pdy = Integer.compare(pdy, 0);

        for (int i = 2; i < path.size(); i++) {
            Cell prev = path.get(i - 1);
            Cell cur = path.get(i);

            int dx = cur.x() - prev.x();
            int dy = cur.y() - prev.y();
            dx = Integer.compare(dx, 0);
            dy = Integer.compare(dy, 0);

            if (dx != pdx || dy != pdy) {
                // 方向发生变化：把拐点加入
                out.add(prev);
                pdx = dx;
                pdy = dy;
            }
        }

        out.add(path.get(path.size() - 1));
        return out;
    }

    // ==================== 内部结构：NodeMap + BinaryHeap ====================

}
