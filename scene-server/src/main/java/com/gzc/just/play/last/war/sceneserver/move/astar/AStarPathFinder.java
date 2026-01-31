package com.gzc.just.play.last.war.sceneserver.move.astar;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;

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
public final class AStarPathFinder {

    public interface DynamicBlockProvider {
        /**
         * @return true 表示该格被动态阻挡占用，不可走。
         */
        boolean isBlocked(int x, int y);
    }

    public record CircleObstacle(double x, double z, double radius) {
    }

    /**
     * 基于“圆形碰撞体离散化”的动态阻挡：判断某个格子方块是否与圆相交。
     */
    public static final class CircleDynamicBlockProvider implements DynamicBlockProvider {

        private final GridNavMap map;
        private final List<CircleObstacle> obstacles;

        public CircleDynamicBlockProvider(GridNavMap map, List<CircleObstacle> obstacles) {
            this.map = map;
            this.obstacles = (obstacles != null) ? obstacles : List.of();
        }

        @Override
        public boolean isBlocked(int x, int y) {
            if (obstacles.isEmpty()) {
                return false;
            }

            // cell 的 AABB（世界坐标）
            double minX = map.getOriginX() + x * map.getCellSize();
            double maxX = minX + map.getCellSize();
            double minZ = map.getOriginZ() + y * map.getCellSize();
            double maxZ = minZ + map.getCellSize();

            for (CircleObstacle c : obstacles) {
                if (circleIntersectsAabb(c.x, c.z, c.radius, minX, minZ, maxX, maxZ)) {
                    return true;
                }
            }
            return false;
        }

        private static boolean circleIntersectsAabb(double cx, double cz, double r,
                                                   double minX, double minZ,
                                                   double maxX, double maxZ) {
            // clamp 圆心到 AABB 上的最近点
            double closestX = clamp(cx, minX, maxX);
            double closestZ = clamp(cz, minZ, maxZ);
            double dx = cx - closestX;
            double dz = cz - closestZ;
            return (dx * dx + dz * dz) <= (r * r);
        }

        private static double clamp(double v, double lo, double hi) {
            if (v < lo) {
                return lo;
            }
            if (v > hi) {
                return hi;
            }
            return v;
        }
    }

    public static final class Options {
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

    private static final int[] NDX = {1, 0, -1, 0, 1, 1, -1, -1};
    private static final int[] NDY = {0, 1, 0, -1, 1, -1, 1, -1};
    private static final int[] NCOST = {10, 10, 10, 10, 14, 14, 14, 14};

    public AStarPathResult findPath(GridNavMap map,
                                   int startX, int startY,
                                   int targetX, int targetY,
                                   boolean ifToTarget,
                                   DynamicBlockProvider dynamic,
                                   Options options) {
        if (map == null) {
            return new AStarPathResult(false, List.of(), 0);
        }
        if (options == null) {
            options = new Options();
        }
        if (dynamic == null) {
            dynamic = (x, y) -> false;
        }

        if (!map.isInside(startX, startY) || !map.isInside(targetX, targetY)) {
            return new AStarPathResult(false, List.of(), 0);
        }

        int sx = startX;
        int sy = startY;
        int tx = targetX;
        int ty = targetY;

        // 对齐 C++：起点/终点若不可走，尝试在附近 ring 内找最近可落点（避免“贴墙点/目标点落在阻挡格”直接失败）。
        if (isBlocked(map, dynamic, sx, sy)) {
            int[] near = findNearestFreeCell(map, dynamic, sx, sy, 6);
            if (near == null) {
                return new AStarPathResult(false, List.of(), 0);
            }
            sx = near[0];
            sy = near[1];
        }

        if (isBlocked(map, dynamic, tx, ty)) {
            int[] near = findNearestFreeCell(map, dynamic, tx, ty, 6);
            if (near == null) {
                return new AStarPathResult(false, List.of(), 0);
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
                int nx = cur.x + NDX[i];
                int ny = cur.y + NDY[i];
                if (!map.isInside(nx, ny)) {
                    continue;
                }

                if (!isStepAllowed(map, dynamic, cur.x, cur.y, nx, ny)) {
                    continue;
                }

                int ng = cur.g + NCOST[i];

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
            return new AStarPathResult(false, List.of(), expanded);
        }

        List<AStarPathResult.Cell> raw = reconstruct(found);
        if (raw.size() > options.maxPathLength) {
            // 对齐 C++ “单次搜索路径长度有限” 的保护策略
            return new AStarPathResult(false, List.of(), expanded);
        }

        List<AStarPathResult.Cell> compressed = compress(raw);
        return new AStarPathResult(true, compressed, expanded);
    }

    private static boolean isGoal(int x, int y, int tx, int ty, boolean ifToTarget, int nearDist) {
        if (ifToTarget) {
            return x == tx && y == ty;
        }
        int md = Math.abs(x - tx) + Math.abs(y - ty);
        return md <= nearDist;
    }

    private static int heuristic(int x, int y, int tx, int ty) {
        int dx = Math.abs(tx - x);
        int dy = Math.abs(ty - y);
        int mini = Math.min(dx, dy);
        int maxi = Math.max(dx, dy);
        return mini * 14 + (maxi - mini) * 10;
    }

    private static boolean isBlocked(GridNavMap map, DynamicBlockProvider dynamic, int x, int y) {
        return map.isStaticBlocked(x, y) || dynamic.isBlocked(x, y);
    }

    /**
     * 在 base 周围寻找最近可走格。
     * <p>
     * 说明：对齐 C++ 的 GetAroundFreePos 思路（ring 搜索），避免起点/终点落在阻挡格导致寻路直接失败。
     */
    private static int[] findNearestFreeCell(GridNavMap map, DynamicBlockProvider dynamic, int baseX, int baseY, int maxRadius) {
        if (map == null || dynamic == null) {
            return null;
        }
        if (!map.isInside(baseX, baseY)) {
            return null;
        }
        if (!isBlocked(map, dynamic, baseX, baseY)) {
            return new int[] {baseX, baseY};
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
                return new int[] {bestX, bestY};
            }
        }

        return null;
    }


    private static boolean isStepAllowed(GridNavMap map, DynamicBlockProvider dynamic,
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

    private static List<AStarPathResult.Cell> reconstruct(Node end) {
        ArrayList<AStarPathResult.Cell> list = new ArrayList<>();
        Node cur = end;
        while (cur != null) {
            list.add(new AStarPathResult.Cell(cur.x, cur.y));
            cur = cur.parent;
        }
        Collections.reverse(list);
        return list;
    }

    /**
     * 路径压缩：合并同方向节点，仅保留拐点与终点。
     */
    private static List<AStarPathResult.Cell> compress(List<AStarPathResult.Cell> path) {
        if (path == null || path.size() <= 2) {
            return path != null ? path : List.of();
        }

        ArrayList<AStarPathResult.Cell> out = new ArrayList<>();
        out.add(path.get(0));

        int pdx = path.get(1).x() - path.get(0).x();
        int pdy = path.get(1).y() - path.get(0).y();
        pdx = Integer.compare(pdx, 0);
        pdy = Integer.compare(pdy, 0);

        for (int i = 2; i < path.size(); i++) {
            AStarPathResult.Cell prev = path.get(i - 1);
            AStarPathResult.Cell cur = path.get(i);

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

    private static final class Node {
        final int x;
        final int y;
        int g;
        int h;
        int f;

        Node parent;

        boolean opened;
        boolean closed;

        int heapIndex = -1;

        private Node(int x, int y) {
            this.x = x;
            this.y = y;
        }
    }

    private static final class NodeMap {
        private final HashMap<Integer, Node> map = new HashMap<>();

        Node getOrCreate(int x, int y) {
            int key = (x << 16) ^ (y & 0xffff);
            Node n = map.get(key);
            if (n == null) {
                n = new Node(x, y);
                map.put(key, n);
            }
            return n;
        }
    }

    private static final class BinaryHeap {
        private final Node[] heap;
        private int size = 0;

        BinaryHeap(int capacity) {
            int cap = Math.max(8, capacity);
            this.heap = new Node[cap];
        }

        boolean isEmpty() {
            return size <= 0;
        }

        void push(Node n) {
            if (size >= heap.length) {
                // 对齐 C++ 的“open 表有上限”：超出直接丢弃（等价于本次搜索更可能失败）。
                return;
            }
            heap[size] = n;
            n.heapIndex = size;
            siftUp(size);
            size++;
        }

        Node popMin() {
            Node min = heap[0];
            size--;
            if (size > 0) {
                Node last = heap[size];
                heap[0] = last;
                last.heapIndex = 0;
                heap[size] = null;
                siftDown(0);
            } else {
                heap[0] = null;
            }
            min.heapIndex = -1;
            return min;
        }

        void decreaseKey(Node n) {
            int idx = n.heapIndex;
            if (idx >= 0) {
                siftUp(idx);
            }
        }

        private void siftUp(int idx) {
            while (idx > 0) {
                int p = (idx - 1) >>> 1;
                if (less(heap[idx], heap[p])) {
                    swap(idx, p);
                    idx = p;
                } else {
                    break;
                }
            }
        }

        private void siftDown(int idx) {
            while (true) {
                int l = (idx << 1) + 1;
                if (l >= size) {
                    break;
                }
                int r = l + 1;
                int m = (r < size && less(heap[r], heap[l])) ? r : l;
                if (less(heap[m], heap[idx])) {
                    swap(m, idx);
                    idx = m;
                } else {
                    break;
                }
            }
        }

        private void swap(int a, int b) {
            Node na = heap[a];
            Node nb = heap[b];
            heap[a] = nb;
            heap[b] = na;
            nb.heapIndex = a;
            na.heapIndex = b;
        }

        private static boolean less(Node a, Node b) {
            if (a.f != b.f) {
                return a.f < b.f;
            }
            // tie-break：h 更小优先（更接近目标）
            return a.h < b.h;
        }
    }
}
