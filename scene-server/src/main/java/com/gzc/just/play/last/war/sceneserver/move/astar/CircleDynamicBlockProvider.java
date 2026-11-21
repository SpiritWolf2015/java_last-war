package com.gzc.just.play.last.war.sceneserver.move.astar;

import java.util.List;

/**
 * 基于“圆形碰撞体离散化”的动态阻挡：判断某个格子方块是否与圆相交。
 */
public final class CircleDynamicBlockProvider implements DynamicBlockProvider {

    final GridNavMap map;

    final List<CircleObstacle> obstacles;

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
            if (circleIntersectsAabb(c.x(), c.z(), c.radius(), minX, minZ, maxX, maxZ)) {
                return true;
            }
        }
        return false;
    }

    boolean circleIntersectsAabb(double cx, double cz, double r,
        double minX, double minZ,
        double maxX, double maxZ) {
        // clamp 圆心到 AABB 上的最近点
        double closestX = clamp(cx, minX, maxX);
        double closestZ = clamp(cz, minZ, maxZ);
        double dx = cx - closestX;
        double dz = cz - closestZ;
        return (dx * dx + dz * dz) <= (r * r);
    }

    double clamp(double v, double lo, double hi) {
        if (v < lo) {
            return lo;
        }
        if (v > hi) {
            return hi;
        }
        return v;
    }
}
