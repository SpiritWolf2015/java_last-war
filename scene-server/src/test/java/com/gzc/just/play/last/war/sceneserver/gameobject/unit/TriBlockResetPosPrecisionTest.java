package com.gzc.just.play.last.war.sceneserver.gameobject.unit;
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
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.move.astar.TriBlockDir;

@DisplayName("tri-block 精确性：ResetPos 可在同一格内找到可落点")
class TriBlockResetPosPrecisionTest {

    static class TestGameUnit extends GameUnit {
        public TestGameUnit(long objectId) {
            super(objectId, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10);
        }

    }

    @Test
    void resetPos_inTriBlockCell_shouldAdjustWithinSameCellWhenPossible() {
        // 1x1 地图：整格不阻挡，但该格存在 tri-block（半格阻挡）
        int w = 1;
        int h = 1;
        List<Boolean> blocked = new ArrayList<>(Collections.nCopies(w * h, Boolean.FALSE));
        List<TriBlockDir> tri = new ArrayList<>(Collections.nCopies(w * h, TriBlockDir.NONE));
        tri.set(0, TriBlockDir.RIGHT_BELOW);

        GridNavMap map = new GridNavMap(0.0, 0.0, 1.0, w, h, blocked, tri);

        // 对齐 C++：A* 寻路阶段不使用 tri-block（tri-block 主要用于移动/ResetPos 的精确判定）。
        // Java 的 GridNavMap.isStaticBlocked(x,y) 当前同样不会因为 tri-block 把整格判为不可走。
        assertFalse(map.isStaticBlocked(0, 0));

        BattleSession session = BattleSessions.create(7002L, "tri-block-reset");
        session.setNavMap(map);

        TestGameUnit u = new TestGameUnit(7002001L);
        QuerySupport.unitQuery().getCombatAccess(u).initialize(u);
        u.setVisible(true);
        u.setActive(true);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setNavMap(u, map);

        session.getCapabilityBundle().registerUnit(u);
        try {
            // 该点落在 RIGHT_BELOW 的阻挡三角内（x+z < 1）
            Position desired = new Position(0.2, 0.0, 0.2);
            assertTrue(session.spaceService().isStaticBlockedAt(desired.getX(), desired.getZ()));

            Position fixed = session.getCapabilityBundle().resetPos(desired, u.getObjectId(), true, false, 2);
            assertNotNull(fixed);
            assertFalse(session.spaceService().isStaticBlockedAt(fixed.getX(), fixed.getZ()));

            // 应该仍在同一格范围内
            assertTrue(fixed.getX() >= 0.0 && fixed.getX() <= 1.0);
            assertTrue(fixed.getZ() >= 0.0 && fixed.getZ() <= 1.0);
        } finally {
            session.getCapabilityBundle().unregisterUnit(u.getObjectId(), "test-cleanup");
        }
    }
}
