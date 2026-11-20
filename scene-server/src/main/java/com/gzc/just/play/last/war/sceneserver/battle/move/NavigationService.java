package com.gzc.just.play.last.war.sceneserver.battle.move;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.space.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitService;
import com.gzc.just.play.last.war.sceneserver.move.astar.AStarPathFinder;
import com.gzc.just.play.last.war.sceneserver.move.astar.AStarPathResult;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.move.astar.WorldPoint;

/**
 * MoveTar 导航服务：承接 A*、动态阻挡收集与路径缓存复用。
 */
@BattleScope
public class NavigationService implements InBattleService {

    private static final Logger LOGGER = LoggerFactory.getLogger(NavigationService.class);

    /** 当前 Java 侧尚无单位碰撞半径数据，这里先用常量近似。 */
    private static final double DEFAULT_UNIT_RADIUS = 0.40;

    /** 对齐 C++ FindDynamicBlock 的“远距离不计入动态阻挡”策略。 */
    private static final double DYNAMIC_BLOCK_NEAR_RANGE = 500.0;

    private static final AStarPathFinder.Options A_STAR_OPTIONS = createAStarOptions();

    private final BattlePathCacheService battlePathCacheService;

    private final AStarPathFinder pathFinder;

    public NavigationService(BattlePathCacheService battlePathCacheService) {
        this(battlePathCacheService, new AStarPathFinder());
    }

    NavigationService(BattlePathCacheService battlePathCacheService, AStarPathFinder pathFinder) {
        this.battlePathCacheService = battlePathCacheService;
        this.pathFinder = pathFinder;
    }

    public void moveToPosition(BattleSession session,
        long userId,
        GameUnit unit,
        double targetX,
        double targetZ,
        double speed) {
        if (unit == null) {
            return;
        }

        try {
            long now = System.currentTimeMillis();
            GridNavMap navMap = session != null ? session.getNavMap() : GameUnitService.getNavMap(unit);
            if (navMap == null || !GameUnitService.canAttemptPathFind(unit, now)) {
                GameUnitService.getMovementAccess(unit).moveToPosition(unit, targetX, targetZ, speed);
                return;
            }

            int startX = navMap.toCellX(unit.getPosX());
            int startY = navMap.toCellY(unit.getPosZ());
            int targetCellX = navMap.toCellX(targetX);
            int targetCellY = navMap.toCellY(targetZ);

            List<AStarPathFinder.CircleObstacle> obstacles = collectDynamicObstacles(session, unit);
            boolean hasDynamicBlock = !obstacles.isEmpty();

            List<AStarPathResult.Cell> path = null;
            if (!hasDynamicBlock) {
                path = battlePathCacheService.getPath(navMap, startX, startY, targetCellX, targetCellY, true);
            }

            if (path == null) {
                AStarPathFinder.DynamicBlockProvider dyn =
                    new AStarPathFinder.CircleDynamicBlockProvider(navMap, obstacles);
                AStarPathResult result =
                    pathFinder.findPath(navMap, startX, startY, targetCellX, targetCellY, true, dyn, A_STAR_OPTIONS);
                if (result.isSuccess() && result.getPath() != null && result.getPath().size() > 1) {
                    path = result.getPath();
                    if (!hasDynamicBlock) {
                        battlePathCacheService.cachePath(navMap, startX, startY, targetCellX, targetCellY, true, path);
                    }
                } else {
                    GameUnitService.getMovementAccess(unit).markPathFindFailed(unit, now);
                }
            }

            if (path != null && path.size() > 1) {
                GameUnitService.getMovementAccess(unit).moveToPositionWithPath(unit,
                    toWaypoints(path, navMap), targetX, targetZ, speed);
                return;
            }
            GameUnitService.getMovementAccess(unit).moveToPosition(unit, targetX, targetZ, speed);
        } catch (Exception e) {
            try {
                GameUnitService.getMovementAccess(unit).markPathFindFailed(unit, System.currentTimeMillis());
            } catch (Exception ignore) {
            }
            GameUnitService.getMovementAccess(unit).moveToPosition(unit, targetX, targetZ, speed);
            long battleId = session != null ? session.getBattleId() : 0L;
            LOGGER.debug("A* pathfinding failed, fallback to direct MoveTar: userId={} battleId={} target=({}, {})",
                userId, battleId, targetX, targetZ, e);
        }
    }

    private List<AStarPathFinder.CircleObstacle> collectDynamicObstacles(BattleSession session, GameUnit unit) {
        List<AStarPathFinder.CircleObstacle> obstacles = new ArrayList<>();
        if (session == null || unit == null
            || BattleUnitImpactService.getImpactType(unit) == GameUnit.ImpactType.NO_IMPACT) {
            return obstacles;
        }

        Collection<GameUnit> allUnits = session.getAllUnits();
        if (allUnits == null || allUnits.isEmpty()) {
            return obstacles;
        }

        double moverRadius = GameUnitService.getCollisionRadius(unit);
        if (moverRadius <= 0) {
            moverRadius = DEFAULT_UNIT_RADIUS;
        }

        for (GameUnit obstacle : allUnits) {
            if (obstacle == null || obstacle == unit) {
                continue;
            }
            if (GameUnitService.isMoving(obstacle)) {
                continue;
            }
            if (!BattleUnitImpactService.ifCanImpact(obstacle) || obstacle.isDead()
                || obstacle.isDestroyed() || !obstacle.isActive()) {
                continue;
            }
            if (!BattleUnitImpactService.canCollideWith(unit, obstacle)) {
                continue;
            }

            double dx = obstacle.getPosX() - unit.getPosX();
            double dz = obstacle.getPosZ() - unit.getPosZ();
            if (Math.abs(dx) > DYNAMIC_BLOCK_NEAR_RANGE || Math.abs(dz) > DYNAMIC_BLOCK_NEAR_RANGE) {
                continue;
            }

            double radius = Math.max(0.0, GameUnitService.getCollisionRadius(obstacle)) + moverRadius;
            if (radius <= 0) {
                radius = DEFAULT_UNIT_RADIUS + moverRadius;
            }
            obstacles.add(new AStarPathFinder.CircleObstacle(obstacle.getPosX(), obstacle.getPosZ(), radius));
        }
        return obstacles;
    }

    private List<WorldPoint> toWaypoints(List<AStarPathResult.Cell> path, GridNavMap navMap) {
        List<WorldPoint> waypoints = new ArrayList<>();
        for (int i = 1; i < path.size(); i++) {
            AStarPathResult.Cell cell = path.get(i);
            waypoints.add(new WorldPoint(navMap.cellCenterX(cell.x()), navMap.cellCenterZ(cell.y())));
        }
        return waypoints;
    }

    private static AStarPathFinder.Options createAStarOptions() {
        AStarPathFinder.Options opt = new AStarPathFinder.Options();
        opt.maxExpandedNodes = 3000;
        opt.maxOpenSize = 200;
        opt.maxPathLength = 120;
        opt.nearTargetManhattanDist = 2;
        return opt;
    }
}
