package com.gzc.just.play.last.war.sceneserver.gameobject.unit;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("移动系统稳定性语义测试")
class GameUnitMovementStabilityTest {

    private static GridNavMap createEmptySmallMap() {
        int w = 40;
        int h = 40;
        boolean[] blocked = new boolean[w * h];
        return new GridNavMap(0, 0, 1.0, w, h, blocked, null);
    }

    @Test
    @DisplayName("DIR：遇到站立单位动态阻挡时不穿模并停止")
    void testDirMoveStopsBeforeDynamicOverlap() {
        GridNavMap map = createEmptySmallMap();
        BattleSession session = new BattleSession(1, "t");
        session.setNavMap(map);

        Hero mover = new Hero(1001, 1, 1, "H1", "p1", GameObjectCamp.RED, 100, 0);
        Hero blocker = new Hero(1002, 2, 1, "H2", "p2", GameObjectCamp.BLUE, 100, 0);

        mover.setPosition(new Position(2, 0, 2));
        blocker.setPosition(new Position(4, 0, 2));

        session.registerUnit(mover);
        session.registerUnit(blocker);

        mover.setNavMap(map);
        blocker.setNavMap(map);

        mover.startMove(new Vector3(1, 0, 0), 5.0);

        long now = System.currentTimeMillis();
        double minDist = Double.MAX_VALUE;

        // 运行一段时间：允许 TryTurnDir 绕行，但不允许“穿模/重叠”。
        for (int i = 0; i < 80; i++) {
            now += 100;
            mover.processHeartbeat(now, 100);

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
        BattleSession session = new BattleSession(2, "t2");
        session.setNavMap(map);

        Hero mover = new Hero(2001, 11, 1, "H1", "p1", GameObjectCamp.RED, 100, 0);
        Hero blocker = new Hero(2002, 12, 1, "H2", "p2", GameObjectCamp.BLUE, 100, 0);

        mover.setPosition(new Position(2, 0, 2));
        blocker.setPosition(new Position(4, 0, 2));

        session.registerUnit(mover);
        session.registerUnit(blocker);

        mover.setNavMap(map);
        blocker.setNavMap(map);

        mover.moveToPosition(12, 2, 5.0);

        long now = System.currentTimeMillis();
        boolean changedDirZ = false;

        for (int i = 0; i < 80 && mover.isMoving(); i++) {
            now += 50;
            mover.processHeartbeat(now, 50);
            Vector3 dir = mover.getDirection();
            if (dir != null && Math.abs(dir.getZ()) > 1e-3) {
                changedDirZ = true;
                break;
            }
        }

        // 若发生重寻路，通常会绕开阻挡而产生 z 分量（不再严格沿 x 轴走）。
        assertTrue(changedDirZ || !mover.isMoving(), "遇到动态阻挡时应尝试重寻路(或最终停止)");
    }
}
