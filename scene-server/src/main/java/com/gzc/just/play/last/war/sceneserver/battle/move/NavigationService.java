package com.gzc.just.play.last.war.sceneserver.battle.move;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitAccessFallbackService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitQueryDao;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.ImpactType;
import com.gzc.just.play.last.war.sceneserver.move.astar.AStarPathFinder;
import com.gzc.just.play.last.war.sceneserver.move.astar.AStarPathResult;
import com.gzc.just.play.last.war.sceneserver.move.astar.Cell;
import com.gzc.just.play.last.war.sceneserver.move.astar.CircleDynamicBlockProvider;
import com.gzc.just.play.last.war.sceneserver.move.astar.CircleObstacle;
import com.gzc.just.play.last.war.sceneserver.move.astar.DynamicBlockProvider;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.move.astar.Options;
import com.gzc.just.play.last.war.sceneserver.move.astar.WorldPoint;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessAStarPathResultQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessWorldPointWriteDao;

/**
 * MoveTar 导航服务：承接 A*、动态阻挡收集与路径缓存复用。
 */
@BattleScope
public class NavigationService implements InBattleService {

    private final GameUnitQueryDao queryDao;

    private final BattleUnitAccessFallbackService accessFallback;

    private final BattleUnitImpactService battleUnitImpactService;

    private static final Logger LOGGER = LoggerFactory.getLogger(NavigationService.class);

    private final Options aStarOptions = createAStarOptions();

    private final BattlePathCacheService battlePathCacheService;

    private final AStarPathFinder pathFinder;

    /** 本场能力发布承载者：读导航网格、全量单位与战斗 ID。 */
    private final BattleCapabilityBundle capabilityBundle;

    private final ProcessAStarPathResultQueryDao pathResultQueryDao;

    private final ProcessWorldPointWriteDao processWorldPointWriteDao;

    @Inject
    public NavigationService(BattlePathCacheService battlePathCacheService, AStarPathFinder pathFinder,
                BattleCapabilityBundle capabilityBundle, BattleUnitImpactService battleUnitImpactService,
            GameUnitQueryDao queryDao, BattleUnitAccessFallbackService accessFallback,
            ProcessAStarPathResultQueryDao pathResultQueryDao,
            ProcessWorldPointWriteDao processWorldPointWriteDao) {
        this.battlePathCacheService = battlePathCacheService;
        this.pathFinder = pathFinder;
        this.capabilityBundle = capabilityBundle;
        this.battleUnitImpactService = battleUnitImpactService;
        this.queryDao = queryDao;
        this.accessFallback = accessFallback;
        this.pathResultQueryDao = pathResultQueryDao;
        this.processWorldPointWriteDao = processWorldPointWriteDao;
    }

    public void moveToPosition(long userId, GameUnit unit, double targetX, double targetZ, double speed) {
        if (unit == null) {
            return;
        }

        try {
            long now = System.currentTimeMillis();
            GridNavMap navMap = capabilityBundle != null ? capabilityBundle.getNavMap()
                : queryDao.getNavMap(unit);
            if (navMap == null || !queryDao.canAttemptPathFind(unit, now)) {
                accessFallback.getMovementAccess(unit).moveToPosition(unit, targetX, targetZ, speed);
                return;
            }

            int startX = navMap.toCellX(unit.getPosX());
            int startY = navMap.toCellY(unit.getPosZ());
            int targetCellX = navMap.toCellX(targetX);
            int targetCellY = navMap.toCellY(targetZ);

            List<CircleObstacle> obstacles = collectDynamicObstacles(unit);
            boolean hasDynamicBlock = !obstacles.isEmpty();

            List<Cell> path = null;
            if (!hasDynamicBlock) {
                path = battlePathCacheService.getPath(navMap, startX, startY, targetCellX, targetCellY, true);
            }

            if (path == null) {
                DynamicBlockProvider dyn =
                    new CircleDynamicBlockProvider(navMap, obstacles);
                AStarPathResult result =
                    pathFinder.findPath(navMap, startX, startY, targetCellX, targetCellY, true, dyn, aStarOptions);
                List<Cell> foundPath = pathResultQueryDao.getPath(result);
                if (pathResultQueryDao.isSuccess(result)
                    && foundPath != null && foundPath.size() > 1) {
                    path = foundPath;
                    if (!hasDynamicBlock) {
                        battlePathCacheService.cachePath(navMap, startX, startY, targetCellX, targetCellY, true, path);
                    }
                } else {
                    accessFallback.getMovementAccess(unit).markPathFindFailed(unit, now);
                }
            }

            if (path != null && path.size() > 1) {
                accessFallback.getMovementAccess(unit).moveToPositionWithPath(unit,
                    toWaypoints(path, navMap), targetX, targetZ, speed);
                return;
            }
            accessFallback.getMovementAccess(unit).moveToPosition(unit, targetX, targetZ, speed);
        } catch (Exception e) {
            try {
                accessFallback.getMovementAccess(unit).markPathFindFailed(unit, System.currentTimeMillis());
            } catch (Exception ignore) {
            }
            accessFallback.getMovementAccess(unit).moveToPosition(unit, targetX, targetZ, speed);
            long battleId = capabilityBundle != null ? capabilityBundle.getBattleId() : 0L;
            LOGGER.debug("A* pathfinding failed, fallback to direct MoveTar: userId={} battleId={} target=({}, {})",
                userId, battleId, targetX, targetZ, e);
        }
    }

    private List<CircleObstacle> collectDynamicObstacles(GameUnit unit) {
        List<CircleObstacle> obstacles = new ArrayList<>();
        if (capabilityBundle == null || unit == null
            || battleUnitImpactService.getImpactType(unit) == ImpactType.NO_IMPACT) {
            return obstacles;
        }

        Collection<GameUnit> allUnits = capabilityBundle.getAllUnits();
        if (allUnits == null || allUnits.isEmpty()) {
            return obstacles;
        }

        double moverRadius = queryDao.getCollisionRadius(unit);
        if (moverRadius <= 0) {
            moverRadius = BattleMoveConsts.DEFAULT_UNIT_RADIUS;
        }

        for (GameUnit obstacle : allUnits) {
            if (obstacle == null || obstacle == unit) {
                continue;
            }
            if (queryDao.isMoving(obstacle)) {
                continue;
            }
            if (!battleUnitImpactService.ifCanImpact(obstacle) || obstacle.isDead()
                || obstacle.isDestroyed() || !obstacle.isActive()) {
                continue;
            }
            if (!battleUnitImpactService.canCollideWith(unit, obstacle)) {
                continue;
            }

            double dx = obstacle.getPosX() - unit.getPosX();
            double dz = obstacle.getPosZ() - unit.getPosZ();
            if (Math.abs(dx) > BattleMoveConsts.DYNAMIC_BLOCK_NEAR_RANGE
                || Math.abs(dz) > BattleMoveConsts.DYNAMIC_BLOCK_NEAR_RANGE) {
                continue;
            }

            double radius = Math.max(0.0, queryDao.getCollisionRadius(obstacle)) + moverRadius;
            if (radius <= 0) {
                radius = BattleMoveConsts.DEFAULT_UNIT_RADIUS + moverRadius;
            }
            obstacles.add(new CircleObstacle(obstacle.getPosX(), obstacle.getPosZ(), radius));
        }
        return obstacles;
    }

    private List<WorldPoint> toWaypoints(List<Cell> path, GridNavMap navMap) {
        List<WorldPoint> waypoints = new ArrayList<>();
        for (int i = 1; i < path.size(); i++) {
            Cell cell = path.get(i);
            waypoints.add(processWorldPointWriteDao.create(
                navMap.cellCenterX(cell.x()), navMap.cellCenterZ(cell.y())));
        }
        return waypoints;
    }

    private Options createAStarOptions() {
        Options opt = new Options();
        opt.maxExpandedNodes = 3000;
        opt.maxOpenSize = 200;
        opt.maxPathLength = 120;
        opt.nearTargetManhattanDist = 2;
        return opt;
    }
}
