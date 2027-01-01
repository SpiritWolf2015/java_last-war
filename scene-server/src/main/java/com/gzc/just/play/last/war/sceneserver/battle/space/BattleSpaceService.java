package com.gzc.just.play.last.war.sceneserver.battle.space;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.ImpactGroup;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.ImpactType;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;

/**
 * battle 级空间服务：统一承载静态阻挡、动态碰撞、ResetPos 与附近可落点搜索。
 */
@BattleScope
public class BattleSpaceService implements InBattleService {

    /** 战斗内值对象构造能力，由编译期图注入。 */
    private final BattleValueFactoryAccess battleValueFactoryAccess;

    private final GameUnitQueryService gameUnitQueryService;

    private final BattleUnitImpactService battleUnitImpactService;

    private final BattleUnitSpaceLookup session;

    private final UnitRegistry unitRegistry;

    @Inject

        public BattleSpaceService(BattleUnitSpaceLookup session, UnitRegistry unitRegistry,
        GameUnitQueryService gameUnitQueryService, BattleUnitImpactService battleUnitImpactService,
            BattleValueFactoryAccess battleValueFactoryAccess) {
        this.battleValueFactoryAccess = battleValueFactoryAccess;

        this.gameUnitQueryService = gameUnitQueryService;
        this.battleUnitImpactService = battleUnitImpactService;
        this.session = session;
        this.unitRegistry = unitRegistry;
    }

    public boolean isStaticBlockedAt(double worldX, double worldZ) {
        GridNavMap map = session.getNavMap();
        return map.isStaticBlockedAt(worldX, worldZ);
    }

    public boolean isDynamicBlockedAt(double worldX, double worldZ, long ignoreObjGuid) {
        var units = unitRegistry.getUnitsMap();
        if (units == null || units.isEmpty()) {
            return false;
        }

        GameUnit mover = (ignoreObjGuid > 0) ? unitRegistry.getUnit(ignoreObjGuid) : null;

        ImpactType moverImpactType = mover != null
            ? battleUnitImpactService.getImpactType(mover) : ImpactType.ALL;
        ImpactGroup moverGroup = mover != null
            ? battleUnitImpactService.getImpactGroupId(mover) : ImpactGroup.ALL;
        double moverRadius = mover != null ? gameUnitQueryService.getCollisionRadius(mover)
            : BattleSpaceConsts.DEFAULT_UNIT_RADIUS;

        if (moverImpactType == ImpactType.NO_IMPACT) {
            return false;
        }

        for (GameUnit u : units.values()) {
            if (u == null) {
                continue;
            }
            long id = u.getObjectId();
            if (id <= 0 || id == ignoreObjGuid) {
                continue;
            }
            if (u.isDead() || !battleUnitImpactService.ifCanImpact(u)) {
                continue;
            }
            if (gameUnitQueryService.isMoving(u)) {
                continue;
            }

            if (moverImpactType == ImpactType.GROUP) {
                ImpactGroup ug = battleUnitImpactService.getImpactGroupId(u);
                if (ug != moverGroup && ug != ImpactGroup.ALL) {
                    continue;
                }
            }

            double dx = u.getPosX() - worldX;
            double dz = u.getPosZ() - worldZ;
            if (Math.abs(dx) > BattleSpaceConsts.DYNAMIC_BLOCK_NEAR_RANGE
                || Math.abs(dz) > BattleSpaceConsts.DYNAMIC_BLOCK_NEAR_RANGE) {
                continue;
            }

            double rr = Math.max(0.0, moverRadius) + Math.max(0.0, gameUnitQueryService.getCollisionRadius(u));
            double rr2 = rr * rr;
            if ((dx * dx + dz * dz) <= rr2) {
                return true;
            }
        }

        return false;
    }

    public boolean ifPosImpact(double worldX, double worldZ, long ignoreObjGuid, boolean checkStatic,
        boolean checkDynamic) {
        if (checkStatic && isStaticBlockedAt(worldX, worldZ)) {
            return true;
        }
        if (checkDynamic && isDynamicBlockedAt(worldX, worldZ, ignoreObjGuid)) {
            return true;
        }
        return false;
    }

    public Position resetPos(Position desired,
        long ignoreObjGuid,
        boolean checkStatic,
        boolean checkDynamic,
        int maxRadiusCells) {
        if (desired == null) {
            return null;
        }
        if (!ifPosImpact(desired.getX(), desired.getZ(), ignoreObjGuid, checkStatic, checkDynamic)) {
            return desired;
        }
        int radius = Math.max(0, maxRadiusCells);
        Position around = getAroundFreePos(desired, ignoreObjGuid, radius, checkDynamic);
        return around != null ? around : desired;
    }

    public Position resetPos(Position desired, long ignoreObjGuid, boolean checkStatic, boolean checkDynamic) {
        return resetPos(desired, ignoreObjGuid, checkStatic, checkDynamic, 8);
    }

    public double[] resetPosByPath(long moverObjGuid,
        double startX,
        double startZ,
        double endX,
        double endZ,
        boolean checkStatic,
        boolean checkDynamic) {
        double[] cur = new double[]{endX, endZ};
        if (checkStatic) {
            cur = adjustMoveByStaticCollision(startX, startZ, cur[0], cur[1]);
        }
        if (checkDynamic) {
            cur = adjustMoveByDynamicCollision(startX, startZ, cur[0], cur[1], moverObjGuid);
        }
        return cur;
    }

    public Position getLastFreePosByPath(Position start,
        Position end,
        long ignoreObjGuid,
        boolean checkStatic,
        boolean checkDynamic) {
        if (start == null || end == null) {
            return null;
        }
        double[] fixed = resetPosByPath(ignoreObjGuid,
            start.getX(),
            start.getZ(),
            end.getX(),
            end.getZ(),
            checkStatic,
            checkDynamic);
        return battleValueFactoryAccess.position(fixed[0], end.getY(), fixed[1]);
    }

    public Position getFirstFreePosByPath(Position start,
        Position end,
        long ignoreObjGuid,
        boolean checkStatic,
        boolean checkDynamic) {
        if (start == null || end == null) {
            return null;
        }
        if (!ifPosImpact(start.getX(), start.getZ(), ignoreObjGuid, checkStatic, checkDynamic)) {
            return battleValueFactoryAccess.position(start.getX(), start.getY(), start.getZ());
        }

        double startX = start.getX();
        double startZ = start.getZ();
        double endX = end.getX();
        double endZ = end.getZ();
        double dx = endX - startX;
        double dz = endZ - startZ;
        double dist2 = dx * dx + dz * dz;
        if (dist2 <= 1e-12) {
            return null;
        }

        double dist = Math.sqrt(dist2);
        GridNavMap map = session.getNavMap();
        double cell = map != null ? Math.max(1e-6, map.getCellSize()) : 1.0;
        double step = Math.max(0.1, cell * 0.5);
        int steps = Math.max(1, (int) Math.ceil(dist / step));

        double blockedX = startX;
        double blockedZ = startZ;
        for (int i = 1; i <= steps; i++) {
            double t = (double) i / (double) steps;
            double x = startX + dx * t;
            double z = startZ + dz * t;
            if (!ifPosImpact(x, z, ignoreObjGuid, checkStatic, checkDynamic)) {
                double[] fixed =
                    refineFirstFreePoint(blockedX, blockedZ, x, z, ignoreObjGuid, checkStatic, checkDynamic);
                return battleValueFactoryAccess.position(fixed[0], start.getY(), fixed[1]);
            }
            blockedX = x;
            blockedZ = z;
        }

        return null;
    }

    public Position getAroundFreePos(Position desired, long ignoreObjGuid, int maxRadiusCells, boolean checkDynamic) {

        if (desired == null) {
            return null;
        }

        GridNavMap map = session.getNavMap();
        double cell = Math.max(1e-6, map.getCellSize());

        int tx = (int) Math.floor((desired.getX() - map.getOriginX()) / cell);
        int ty = (int) Math.floor((desired.getZ() - map.getOriginZ()) / cell);

        int baseX = Math.max(0, Math.min(map.getWidth() - 1, tx));
        int baseY = Math.max(0, Math.min(map.getHeight() - 1, ty));

        Position baseCandidate = pickFreePosInCell(map, baseX, baseY, desired, ignoreObjGuid, checkDynamic);
        if (baseCandidate != null) {
            return baseCandidate;
        }

        if (maxRadiusCells < 0) {
            maxRadiusCells = 0;
        }

        Position best = null;
        double bestD2 = Double.MAX_VALUE;

        for (int r = 1; r <= maxRadiusCells; r++) {
            boolean foundInRing = false;

            for (int dx = -r; dx <= r; dx++) {
                for (int dy = -r; dy <= r; dy++) {
                    if (Math.abs(dx) != r && Math.abs(dy) != r) {
                        continue;
                    }
                    int cx = baseX + dx;
                    int cy = baseY + dy;
                    if (!map.isInside(cx, cy)) {
                        continue;
                    }
                    if (map.isSquareBlocked(cx, cy)) {
                        continue;
                    }

                    Position cand = pickFreePosInCell(map, cx, cy, desired, ignoreObjGuid, checkDynamic);
                    if (cand == null) {
                        continue;
                    }

                    foundInRing = true;
                    double ddx = cand.getX() - desired.getX();
                    double ddz = cand.getZ() - desired.getZ();
                    double d2 = ddx * ddx + ddz * ddz;
                    if (d2 < bestD2) {
                        bestD2 = d2;
                        best = cand;
                    }
                }
            }

            if (foundInRing && best != null) {
                break;
            }
        }

        return best != null ? best : desired;
    }

    private double[] adjustMoveByStaticCollision(double startX, double startZ, double endX, double endZ) {
        if (isStaticBlockedAt(startX, startZ)) {
            return new double[]{startX, startZ};
        }

        double dx = endX - startX;
        double dz = endZ - startZ;
        double dist2 = dx * dx + dz * dz;
        if (dist2 <= 1e-12) {
            return new double[]{endX, endZ};
        }

        double dist = Math.sqrt(dist2);
        GridNavMap map = session.getNavMap();
        double cell = Math.max(1e-6, map.getCellSize());
        double step = Math.max(0.1, cell * 0.5);
        int steps = (int) Math.ceil(dist / step);
        if (steps < 1) {
            steps = 1;
        }

        double lastFreeX = startX;
        double lastFreeZ = startZ;

        for (int i = 1; i <= steps; i++) {
            double t = (double) i / (double) steps;
            double x = startX + dx * t;
            double z = startZ + dz * t;

            if (isStaticBlockedAt(x, z)) {
                double lo = 0.0;
                double hi = 1.0;
                for (int k = 0; k < 18; k++) {
                    double mid = (lo + hi) * 0.5;
                    double mx = lastFreeX + (x - lastFreeX) * mid;
                    double mz = lastFreeZ + (z - lastFreeZ) * mid;
                    if (isStaticBlockedAt(mx, mz)) {
                        hi = mid;
                    } else {
                        lo = mid;
                    }
                }
                double fx = lastFreeX + (x - lastFreeX) * lo;
                double fz = lastFreeZ + (z - lastFreeZ) * lo;
                return new double[]{fx, fz};
            }

            lastFreeX = x;
            lastFreeZ = z;
        }

        return new double[]{endX, endZ};
    }

    private double[] adjustMoveByDynamicCollision(double startX, double startZ, double endX, double endZ,
        long moverObjGuid) {
        double dx = endX - startX;
        double dz = endZ - startZ;
        double dist2 = dx * dx + dz * dz;
        if (dist2 <= 1e-12) {
            return new double[]{endX, endZ};
        }

        double dist = Math.sqrt(dist2);
        GridNavMap map = session.getNavMap();
        double cell = Math.max(1e-6, map.getCellSize());
        double step = Math.max(0.1, cell * 0.5);

        int steps = (int) Math.ceil(dist / step);
        if (steps < 1) {
            steps = 1;
        }

        double lastFreeX = startX;
        double lastFreeZ = startZ;

        for (int i = 1; i <= steps; i++) {
            double t = (double) i / (double) steps;
            double x = startX + dx * t;
            double z = startZ + dz * t;

            if (isDynamicBlockedAt(x, z, moverObjGuid)) {
                double lo = 0.0;
                double hi = 1.0;
                for (int k = 0; k < 18; k++) {
                    double mid = (lo + hi) * 0.5;
                    double mx = lastFreeX + (x - lastFreeX) * mid;
                    double mz = lastFreeZ + (z - lastFreeZ) * mid;
                    if (isDynamicBlockedAt(mx, mz, moverObjGuid)) {
                        hi = mid;
                    } else {
                        lo = mid;
                    }
                }
                double fx = lastFreeX + (x - lastFreeX) * lo;
                double fz = lastFreeZ + (z - lastFreeZ) * lo;
                return new double[]{fx, fz};
            }

            lastFreeX = x;
            lastFreeZ = z;
        }

        return new double[]{endX, endZ};
    }

    private double[] refineFirstFreePoint(double blockedX,
        double blockedZ,
        double freeX,
        double freeZ,
        long ignoreObjGuid,
        boolean checkStatic,
        boolean checkDynamic) {
        double lo = 0.0;
        double hi = 1.0;
        for (int k = 0; k < 18; k++) {
            double mid = (lo + hi) * 0.5;
            double mx = blockedX + (freeX - blockedX) * mid;
            double mz = blockedZ + (freeZ - blockedZ) * mid;
            if (ifPosImpact(mx, mz, ignoreObjGuid, checkStatic, checkDynamic)) {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        double fx = blockedX + (freeX - blockedX) * hi;
        double fz = blockedZ + (freeZ - blockedZ) * hi;
        return new double[]{fx, fz};
    }

    private Position pickFreePosInCell(GridNavMap map,

        int cellX,
        int cellY,
        Position desired,
        long ignoreObjGuid,
        boolean checkDynamic) {
        if (map == null || desired == null) {
            return null;
        }
        if (!map.isInside(cellX, cellY)) {
            return null;
        }
        if (map.isSquareBlocked(cellX, cellY)) {
            return null;
        }

        double cellSize = map.getCellSize();
        double left = map.getOriginX() + cellX * cellSize;
        double bottom = map.getOriginZ() + cellY * cellSize;
        double eps = Math.max(1e-6, cellSize * 0.02);

        double desiredX = desired.getX();
        double desiredZ = desired.getZ();
        double projX = clamp(desiredX, left + eps, left + cellSize - eps);
        double projZ = clamp(desiredZ, bottom + eps, bottom + cellSize - eps);

        double[] sampleRatios = new double[]{0.5, 0.25, 0.75};

        Position best = null;
        double bestD2 = Double.MAX_VALUE;

        best = tryPickCandidate(projX, projZ, desired, ignoreObjGuid, checkDynamic, best, bestD2);
        if (best != null) {
            double ddx = best.getX() - desiredX;
            double ddz = best.getZ() - desiredZ;
            bestD2 = ddx * ddx + ddz * ddz;
            if (bestD2 <= 1e-12) {
                return best;
            }
        }

        for (double rx : sampleRatios) {
            for (double rz : sampleRatios) {
                double wx = left + rx * cellSize;
                double wz = bottom + rz * cellSize;
                Position next = tryPickCandidate(wx, wz, desired, ignoreObjGuid, checkDynamic, best, bestD2);
                if (next != null) {
                    double ddx = next.getX() - desiredX;
                    double ddz = next.getZ() - desiredZ;
                    double d2 = ddx * ddx + ddz * ddz;
                    if (d2 < bestD2) {
                        bestD2 = d2;
                        best = next;
                    }
                }
            }
        }

        return best;
    }

    private Position tryPickCandidate(double wx,
        double wz,
        Position desired,
        long ignoreObjGuid,
        boolean checkDynamic,
        Position currentBest,
        double currentBestD2) {
        if (ifPosImpact(wx, wz, ignoreObjGuid, true, checkDynamic)) {
            return null;
        }

        Position cand = battleValueFactoryAccess.position(wx, desired.getY(), wz);
        if (currentBest == null) {
            return cand;
        }

        double ddx = wx - desired.getX();
        double ddz = wz - desired.getZ();
        double d2 = ddx * ddx + ddz * ddz;
        return (d2 < currentBestD2) ? cand : null;
    }

    private double clamp(double v, double lo, double hi) {
        if (v < lo) {
            return lo;
        }
        if (v > hi) {
            return hi;
        }
        return v;
    }
}
