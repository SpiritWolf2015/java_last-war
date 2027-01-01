package com.gzc.just.play.last.war.sceneserver.gameobject.unit;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.move.astar.AStarPathFinder;
import com.gzc.just.play.last.war.sceneserver.move.astar.AStarPathResult;
import com.gzc.just.play.last.war.sceneserver.move.astar.Cell;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.move.astar.Options;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessAStarPathResultWriteDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;

@DisplayName("移动系统稳定性语义测试")
class GameUnitMovementStabilityTest {

    private static GridNavMap createEmptySmallMap() {
        int w = 40;
        int h = 40;
        List<Boolean> blocked = new ArrayList<>(Collections.nCopies(w * h, Boolean.FALSE));
        return new GridNavMap(0, 0, 1.0, w, h, blocked, null);
    }

    @Test
    @DisplayName("DIR：遇到站立单位动态阻挡时不穿模并停止")
    void testDirMoveStopsBeforeDynamicOverlap() {
        GridNavMap map = createEmptySmallMap();
        BattleSession session = BattleSessions.create(1, "t");
        session.setNavMap(map);

        Hero mover = new Hero(1001, 1, 1, "H1", "p1", GameObjectCamp.CAMP_1, 100, 0,
            session.getCapabilityBundle());
        Hero blocker = new Hero(1002, 2, 1, "H2", "p2", GameObjectCamp.CAMP_2, 100, 0,
            session.getCapabilityBundle());

        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(mover,
            new Position(2, 0, 2));
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(blocker,
            new Position(4, 0, 2));

        session.getCapabilityBundle().registerUnit(mover);
        session.getCapabilityBundle().registerUnit(blocker);

        new GameUnitWriteDao(new SkillStateAccessImpl()).setNavMap(mover, map);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setNavMap(blocker, map);

        QuerySupport.unitQuery().getMovementAccess(mover).startMove(mover, new Vector3(1, 0, 0), 5.0);

        long now = System.currentTimeMillis();
        double minDist = Double.MAX_VALUE;

        // 运行一段时间：允许 TryTurnDir 绕行，但不允许"穿模/重叠"。
        for (int i = 0; i < 80; i++) {
            now += 100;
            QuerySupport.unitQuery().getCombatAccess(mover).onHeartBeat(mover, now, 100);

            double dx = mover.getPosX() - blocker.getPosX();
            double dz = mover.getPosZ() - blocker.getPosZ();
            double d = Math.sqrt(dx * dx + dz * dz);
            minDist = Math.min(minDist, d);
        }

        // DEFAULT_UNIT_RADIUS(0.40) + DEFAULT_UNIT_RADIUS(0.40) = 0.8
        assertTrue(minDist >= 0.79, "移动过程中不应与站立单位发生穿模/重叠");

    }

    @Test
    @DisplayName("TARGET：直线追目标遇到动态阻挡时尝试重寻路")
    void testTargetMoveRepathOnDynamicBlock() {
        GridNavMap map = createEmptySmallMap();
        BattleSession session = BattleSessions.create(2, "t2");
        session.setNavMap(map);

        Hero mover = new Hero(2001, 11, 1, "H1", "p1", GameObjectCamp.CAMP_1, 100, 0,
            session.getCapabilityBundle());
        Hero blocker = new Hero(2002, 12, 1, "H2", "p2", GameObjectCamp.CAMP_2, 100, 0,
            session.getCapabilityBundle());

        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(mover,
            new Position(2, 0, 2));
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(blocker,
            new Position(4, 0, 2));

        session.getCapabilityBundle().registerUnit(mover);
        session.getCapabilityBundle().registerUnit(blocker);

        new GameUnitWriteDao(new SkillStateAccessImpl()).setNavMap(mover, map);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setNavMap(blocker, map);

        QuerySupport.unitQuery().getMovementAccess(mover).moveToPosition(mover, 12, 2, 5.0);

        long now = System.currentTimeMillis();
        boolean changedDirZ = false;

        for (int i = 0; i < 80 && QuerySupport.unitQuery().isMoving(mover); i++) {
            now += 50;
            QuerySupport.unitQuery().getCombatAccess(mover).onHeartBeat(mover, now, 50);
            Vector3 dir = new GameObjectService(new ProcessGameObjectQueryDao(),
                new GameObjectWriteDao(), BattleValueFactoryServices.DAO).getDirection(mover);
            if (dir != null && Math.abs(dir.getZ()) > 1e-3) {
                changedDirZ = true;
                break;
            }
        }

        // 若发生重寻路，通常会绕开阻挡而产生 z 分量（不再严格沿 x 轴走）。
        assertTrue(changedDirZ || !QuerySupport.unitQuery().isMoving(mover), "遇到动态阻挡时应尝试重寻路(或最终停止)");
    }

    @Test
    @DisplayName("ResetPos：静态阻挡点会被修正到附近可落点")
    void testResetPosStaticBlockedMovesToNearest() {
        int w = 40;
        int h = 40;
        List<Boolean> blocked = new ArrayList<>(Collections.nCopies(w * h, Boolean.FALSE));

        // 阻挡格：(5,5)
        blocked.set(5 + 5 * w, Boolean.TRUE);

        GridNavMap map = new GridNavMap(0, 0, 1.0, w, h, blocked, null);
        BattleSession session = BattleSessions.create(3, "t3");
        session.setNavMap(map);

        Position desired = new Position(5.5, 0, 5.5);
        assertTrue(session.spaceService().isStaticBlockedAt(desired.getX(), desired.getZ()));

        Position fixed = session.getCapabilityBundle().resetPos(desired, 9999L, true, false, 6);
        assertNotNull(fixed);
        assertFalse(session.spaceService().isStaticBlockedAt(fixed.getX(), fixed.getZ()), "修正后落点应为静态可走");
    }

    @Test
    @DisplayName("ResetPos：动态阻挡点会被修正到附近非重叠点")
    void testResetPosDynamicBlockedMovesToNearest() {
        GridNavMap map = createEmptySmallMap();
        BattleSession session = BattleSessions.create(4, "t4");
        session.setNavMap(map);

        Hero blocker = new Hero(4002, 22, 1, "B", "p2", GameObjectCamp.CAMP_2, 100, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(blocker,
            new Position(6, 0, 6));
        new GameUnitWriteDao(new SkillStateAccessImpl()).setNavMap(blocker, map);
        session.getCapabilityBundle().registerUnit(blocker);

        Position desired = new Position(6, 0, 6);
        long ignoreId = 9999L;
        assertTrue(session.spaceService().isDynamicBlockedAt(desired.getX(), desired.getZ(), ignoreId));

        Position fixed = session.getCapabilityBundle().resetPos(desired, ignoreId, true, true, 6);
        assertNotNull(fixed);
        assertFalse(session.spaceService().isDynamicBlockedAt(fixed.getX(), fixed.getZ(), ignoreId), "修正后落点不应与站立单位重叠");
    }

    @Test
    @DisplayName("GetLastFreePosByPath：沿路径前进时返回撞墙前最后可落点")
    void testGetLastFreePosByPathReturnsBoundaryPointBeforeBlockedCell() {
        int w = 5;
        int h = 1;
        List<Boolean> blocked = new ArrayList<>(Collections.nCopies(w * h, Boolean.FALSE));
        blocked.set(2, Boolean.TRUE);
        GridNavMap map = new GridNavMap(0, 0, 1.0, w, h, blocked, null);
        BattleSession session = BattleSessions.create(43, "last-free");
        session.setNavMap(map);

        Position start = new Position(0.5, 0, 0.5);
        Position end = new Position(4.5, 0, 0.5);
        Position fixed = session.getLastFreePosByPath(start, end, 9999L, true, false);

        assertNotNull(fixed);
        assertFalse(session.spaceService().isStaticBlockedAt(fixed.getX(), fixed.getZ()));
        assertTrue(fixed.getX() < 2.0, "最后可落点应停在阻挡边界之前");
        assertTrue(fixed.getX() > 1.8, "最后可落点应贴近阻挡边界，而不是跳到更远位置");
        assertEquals(0.5, fixed.getZ(), 1e-6);
    }

    @Test
    @DisplayName("GetFirstFreePosByPath：阻挡目标会沿原路径回退到首个可落点")
    void testGetFirstFreePosByPathBacktracksAlongPathInsteadOfJumpingSideways() {
        int w = 5;
        int h = 1;
        List<Boolean> blocked = new ArrayList<>(Collections.nCopies(w * h, Boolean.FALSE));
        blocked.set(2, Boolean.TRUE);
        GridNavMap map = new GridNavMap(0, 0, 1.0, w, h, blocked, null);
        BattleSession session = BattleSessions.create(44, "first-free");
        session.setNavMap(map);

        Position blockedTarget = new Position(2.5, 0, 0.5);
        Position current = new Position(0.5, 0, 0.5);
        assertTrue(session.spaceService().isStaticBlockedAt(blockedTarget.getX(), blockedTarget.getZ()));

        Position fixed = session.getCapabilityBundle().getFirstFreePosByPath(blockedTarget, current, 9999L, true,
            false);

        assertNotNull(fixed);
        assertFalse(session.spaceService().isStaticBlockedAt(fixed.getX(), fixed.getZ()));
        assertTrue(fixed.getX() < 2.0, "首个可落点应沿原路径退回到阻挡边界之前");
        assertTrue(fixed.getX() > 1.8, "首个可落点应贴近阻挡边界，而不是横向跳到其他格");
        assertEquals(0.5, fixed.getZ(), 1e-6);
    }

    @Test
    @DisplayName("Teleport：落点在静态阻挡格时会被 ResetPos 修正")
    void testTeleportToStaticBlockedIsFixedByResetPos() {

        int w = 40;
        int h = 40;
        List<Boolean> blocked = new ArrayList<>(Collections.nCopies(w * h, Boolean.FALSE));
        blocked.set(5 + 5 * w, Boolean.TRUE);

        GridNavMap map = new GridNavMap(0, 0, 1.0, w, h, blocked, null);
        BattleSession session = BattleSessions.create(41, "tp");
        session.setNavMap(map);

        Hero mover = new Hero(41001, 1, 1, "H1", "p1", GameObjectCamp.CAMP_1, 100, 0,
            session.getCapabilityBundle());
        new GameUnitWriteDao(new SkillStateAccessImpl()).setNavMap(mover, map);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(mover,
            new Position(2.5, 0, 2.5));
        session.getCapabilityBundle().registerUnit(mover);

        Position desired = new Position(5.5, 0, 5.5);
        assertTrue(session.spaceService().isStaticBlockedAt(desired.getX(), desired.getZ()));

        QuerySupport.unitQuery().getMovementAccess(mover).teleportTo(mover, desired);

        assertFalse(session.spaceService().isStaticBlockedAt(mover.getPosX(), mover.getPosZ()), "Teleport 后落点应为静态可走");
    }

    @Test
    @DisplayName("ForceMove：ifImpact=false 时结束落点也会被 ResetPos 修正")
    void testForceMoveEndFixesBlockedWhenNoImpact() {
        int w = 40;
        int h = 40;
        List<Boolean> blocked = new ArrayList<>(Collections.nCopies(w * h, Boolean.FALSE));
        // 阻挡格：(5,2)
        blocked.set(5 + 2 * w, Boolean.TRUE);

        GridNavMap map = new GridNavMap(0, 0, 1.0, w, h, blocked, null);
        BattleSession session = BattleSessions.create(42, "fm");
        session.setNavMap(map);

        Hero mover = new Hero(42001, 1, 1, "H1", "p1", GameObjectCamp.CAMP_1, 100, 0,
            session.getCapabilityBundle());
        new GameUnitWriteDao(new SkillStateAccessImpl()).setNavMap(mover, map);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(mover,
            new Position(2.5, 0, 2.5));
        session.getCapabilityBundle().registerUnit(mover);

        // 让 FORCE 位移在 300ms 时落到 (5.5, 2.5)（阻挡格中心）。
        long start = System.currentTimeMillis();
        QuerySupport.unitQuery().getMovementAccess(mover).startForceMove(mover, 1, new Vector3(1, 0, 0), 10.0, 350,
            false, null);

        long now = start;
        for (int i = 0; i < 10; i++) {
            now += 100;
            QuerySupport.unitQuery().getCombatAccess(mover).onHeartBeat(mover, now, 100);
        }

        assertFalse(QuerySupport.unitQuery().isMoving(mover), "期望 FORCE 位移到期后停止");
        assertFalse(session.spaceService().isStaticBlockedAt(mover.getPosX(), mover.getPosZ()), "结束落点不应在静态阻挡格");
    }

    @Test
    @DisplayName("A*：终点在阻挡格时回退到邻近可走格继续寻路")
    void testAStarTargetBlockedFallbackToNearestFree() {
        int w = 10;
        int h = 10;
        List<Boolean> blocked = new ArrayList<>(Collections.nCopies(w * h, Boolean.FALSE));
        blocked.set(5 + 5 * w, Boolean.TRUE);
        GridNavMap map = new GridNavMap(0, 0, 1.0, w, h, blocked, null);

        AStarPathFinder finder = new AStarPathFinder(new ProcessAStarPathResultWriteDao());
        Options opt = new Options();

        AStarPathResult r = finder.findPath(map,
            2, 2,
            5, 5,
            true,
            (x, y) -> false,
            opt);

        assertTrue(r.isSuccess(), "目标格阻挡时应尝试邻近可走格");
        assertNotNull(r.getPath());
        assertFalse(r.getPath().isEmpty());

        Cell last = r.getPath().get(r.getPath().size() - 1);
        assertFalse(map.isStaticBlocked(last.x(), last.y()), "终止点应为可走格");
    }

    @Test
    @DisplayName("DynamicBlock：Group 仅与同组/ALL组碰撞")
    void testDynamicBlockGroupOnlyCollidesWithSameGroupOrAll() {
        GridNavMap map = createEmptySmallMap();
        BattleSession session = BattleSessions.create(5, "grp");
        session.setNavMap(map);

        Hero mover = new Hero(5001, 1, 1, "H1", "p1", GameObjectCamp.CAMP_1, 100, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(mover,
            new Position(2, 0, 2));
        new GameUnitWriteDao(new SkillStateAccessImpl()).setNavMap(mover, map);

        DummyUnit soldier = new DummyUnit(5002, GameObjectType.SOLDIER, GameObjectCamp.CAMP_2);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(soldier,
            new Position(2.6, 0, 2));
        new GameUnitWriteDao(new SkillStateAccessImpl()).setNavMap(soldier, map);

        DummyUnit building = new DummyUnit(5003, GameObjectType.BUILDING, GameObjectCamp.CAMP_2);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(building,
            new Position(2.6, 0, 2));
        new GameUnitWriteDao(new SkillStateAccessImpl()).setNavMap(building, map);

        session.getCapabilityBundle().registerUnit(mover);
        session.getCapabilityBundle().registerUnit(soldier);

        // HERO(GROUP) 与 SOLDIER(GROUP) 不同组：不应认为阻挡。
        assertFalse(session.spaceService().isDynamicBlockedAt(
            soldier.getPosX(), soldier.getPosZ(), mover.getObjectId()));

        // BUILDING(ALL) 属于 ALL 组：应始终作为阻挡。
        session.getCapabilityBundle().registerUnit(building);
        assertTrue(session.spaceService().isDynamicBlockedAt(
            building.getPosX(), building.getPosZ(), mover.getObjectId()));
    }

    @Test
    @DisplayName("DynamicBlock：NoImpact 不产生动态碰撞")
    void testDynamicBlockNoImpactSkipsCollision() {
        GridNavMap map = createEmptySmallMap();
        BattleSession session = BattleSessions.create(6, "noimpact");
        session.setNavMap(map);

        NoImpactUnit mover = new NoImpactUnit(6001, GameObjectCamp.CAMP_1);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(mover,
            new Position(2, 0, 2));
        new GameUnitWriteDao(new SkillStateAccessImpl()).setNavMap(mover, map);

        Hero blocker = new Hero(6002, 2, 1, "B", "p2", GameObjectCamp.CAMP_2, 100, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(blocker,
            new Position(2.2, 0, 2));
        new GameUnitWriteDao(new SkillStateAccessImpl()).setNavMap(blocker, map);

        session.getCapabilityBundle().registerUnit(mover);
        session.getCapabilityBundle().registerUnit(blocker);

        assertFalse(session.spaceService().isDynamicBlockedAt(
            blocker.getPosX(), blocker.getPosZ(), mover.getObjectId()));
    }

    @Test
    @DisplayName("DIR：不同碰撞组的单位不应阻挡移动")
    void testDirMoveIgnoresDifferentImpactGroup() {
        GridNavMap map = createEmptySmallMap();
        BattleSession session = BattleSessions.create(7, "grp-move");
        session.setNavMap(map);

        Hero mover = new Hero(7001, 1, 1, "H1", "p1", GameObjectCamp.CAMP_1, 100, 0,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(mover,
            new Position(2, 0, 2));
        new GameUnitWriteDao(new SkillStateAccessImpl()).setNavMap(mover, map);

        // SOLDIER 与 HERO 不同 ImpactGroup（默认都是 GROUP 碰撞，但组不同）
        DummyUnit soldier = new DummyUnit(7002, GameObjectType.SOLDIER, GameObjectCamp.CAMP_2);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(soldier,
            new Position(4, 0, 2));
        new GameUnitWriteDao(new SkillStateAccessImpl()).setNavMap(soldier, map);

        session.getCapabilityBundle().registerUnit(mover);
        session.getCapabilityBundle().registerUnit(soldier);

        QuerySupport.unitQuery().getMovementAccess(mover).startMove(mover, new Vector3(1, 0, 0), 2.0);

        long now = System.currentTimeMillis();
        for (int i = 0; i < 30 && QuerySupport.unitQuery().isMoving(mover); i++) {
            now += 100;
            QuerySupport.unitQuery().getCombatAccess(mover).onHeartBeat(mover, now, 100);
        }

        assertTrue(mover.getPosX() > 4.5, "不同碰撞组不应导致 mover 在 soldier 前停住");
    }

    private static class DummyUnit extends GameUnit {
        DummyUnit(long objectId, GameObjectType type, GameObjectCamp camp) {
            super(objectId, type, camp, 100, 0, 0, 0, 0);
        }

    }

    private static final class NoImpactUnit extends DummyUnit {
        NoImpactUnit(long objectId, GameObjectCamp camp) {
            super(objectId, GameObjectType.HERO, camp);
            setImpactTypeOverride(ImpactType.NO_IMPACT);
        }
    }
}
