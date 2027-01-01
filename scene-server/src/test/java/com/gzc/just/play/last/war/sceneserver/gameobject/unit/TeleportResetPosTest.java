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
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;

@DisplayName("ResetPos：瞬移到阻挡点会修正到最近可走点")
class TeleportResetPosTest {

    static class TestGameUnit extends GameUnit {
        public TestGameUnit(long objectId) {
            super(objectId, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10);
        }

        public TestGameUnit(long objectId, BattleSession session) {
            super(objectId, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10,
                session.getCapabilityBundle());
        }

    }

    @Test
    void teleportToBlockedPos_shouldResetToNearbyFreeCell() {
        // 5x5 地图，阻挡 (2,2)
        int w = 5;
        int h = 5;
        List<Boolean> blocked = new ArrayList<>(Collections.nCopies(w * h, Boolean.FALSE));
        blocked.set(2 + 2 * w, Boolean.TRUE);

        GridNavMap map = new GridNavMap(0.0, 0.0, 1.0, w, h, blocked, null);

        BattleSession session = BattleSessions.create(7001L, "teleport");
        session.setNavMap(map);

        TestGameUnit u = new TestGameUnit(7001001L, session);
        QuerySupport.unitQuery().getCombatAccess(u).initialize(u);
        u.setVisible(true);
        u.setActive(true);
        u.setPosX(0.5);
        u.setPosZ(0.5);

        session.getCapabilityBundle().registerUnit(u);
        try {
            // 目标点落在阻挡格中心
            Position desired = new Position(2.5, 0.0, 2.5);
            assertTrue(session.spaceService().isStaticBlockedAt(desired.getX(), desired.getZ()));

            QuerySupport.unitQuery().getMovementAccess(u).teleportTo(u, desired);

            Position actual = new GameObjectService(new ProcessGameObjectQueryDao(),
                new GameObjectWriteDao(), BattleValueFactoryServices.DAO).getPosition(u);
            assertNotNull(actual);

            // 不能仍在阻挡格
            assertFalse(session.spaceService().isStaticBlockedAt(actual.getX(), actual.getZ()));

            int cx = (int) Math.floor((actual.getX() - map.getOriginX()) / map.getCellSize());
            int cy = (int) Math.floor((actual.getZ() - map.getOriginZ()) / map.getCellSize());
            assertFalse(cx == 2 && cy == 2, "should not stay in blocked cell");

            // 应该确实发生了修正（多数情况下会移动到相邻格中心）
            assertTrue(
                Math.abs(actual.getX() - desired.getX()) > 1e-6 || Math.abs(actual.getZ() - desired.getZ()) > 1e-6);
        } finally {
            session.getCapabilityBundle().unregisterUnit(u.getObjectId(), "test-cleanup");
        }
    }
}
