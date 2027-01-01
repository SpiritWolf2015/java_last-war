package com.gzc.just.play.last.war.sceneserver.battle.manager;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.ImpactGroup;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.ImpactType;

@DisplayName("动态碰撞/组碰撞：配置驱动回归")
class DynamicCollisionConfigDrivenTest {

    private static class TestUnit extends GameUnit {
        public TestUnit(long objectId, GameObjectType objectType, GameObjectCamp camp) {
            super(objectId, objectType, camp, 1000, 1000, 0, 0, 0);
        }

    }

    @Test
    @DisplayName("GROUP 碰撞：不同组不碰撞，同组/ALL 组才碰撞")
    void groupCollision_obeysGroupAndAllRules() {
        BattleSession session = BattleSessions.create(1L, "dyn-collision-1");

        TestUnit mover = new TestUnit(10001L, GameObjectType.HERO, GameObjectCamp.CAMP_1);
        mover.setPosX(0);
        mover.setPosZ(0);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setCollisionRadius(mover, 0.5);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setImpactType(mover, ImpactType.GROUP);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setImpactGroupId(mover,
            ImpactGroup.HERO);

        TestUnit obstacleOtherGroup = new TestUnit(10002L, GameObjectType.SOLDIER, GameObjectCamp.CAMP_2);
        obstacleOtherGroup.setPosX(0);
        obstacleOtherGroup.setPosZ(0);
        new GameUnitWriteDao(
            new SkillStateAccessImpl()).setCollisionRadius(obstacleOtherGroup, 0.5);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setImpactType(obstacleOtherGroup,
            ImpactType.GROUP);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setImpactGroupId(obstacleOtherGroup,
            ImpactGroup.SOLDIER);

        TestUnit obstacleAll = new TestUnit(10003L, GameObjectType.BUILDING, GameObjectCamp.CAMP_2);
        obstacleAll.setPosX(0);
        obstacleAll.setPosZ(0);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setCollisionRadius(obstacleAll, 0.5);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setImpactType(obstacleAll,
            ImpactType.ALL);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setImpactGroupId(obstacleAll,
            ImpactGroup.ALL);

        session.getCapabilityBundle().registerUnit(mover);
        session.getCapabilityBundle().registerUnit(obstacleOtherGroup);

        // mover=GROUP(HERO)，遇到 SOLDIER 组不应碰撞
        assertFalse(session.spaceService().isDynamicBlockedAt(0, 0, mover.getObjectId()));

        // 把 ALL 组障碍也加入：mover=GROUP 应与 ALL 组碰撞
        session.getCapabilityBundle().registerUnit(obstacleAll);
        assertTrue(session.spaceService().isDynamicBlockedAt(0, 0, mover.getObjectId()));

        session.getCapabilityBundle().unregisterUnit(mover.getObjectId(), "test-end");
        session.getCapabilityBundle().unregisterUnit(obstacleOtherGroup.getObjectId(), "test-end");
        session.getCapabilityBundle().unregisterUnit(obstacleAll.getObjectId(), "test-end");
    }

    @Test
    @DisplayName("ALL 碰撞：应与任意组碰撞")
    void allCollision_hitsAnyGroup() {
        BattleSession session = BattleSessions.create(1L, "dyn-collision-2");

        TestUnit mover = new TestUnit(11001L, GameObjectType.HERO, GameObjectCamp.CAMP_1);
        mover.setPosX(0);
        mover.setPosZ(0);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setCollisionRadius(mover, 0.5);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setImpactType(mover, ImpactType.ALL);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setImpactGroupId(mover,
            ImpactGroup.HERO);

        TestUnit obstacle = new TestUnit(11002L, GameObjectType.SOLDIER, GameObjectCamp.CAMP_2);
        obstacle.setPosX(0);
        obstacle.setPosZ(0);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setCollisionRadius(obstacle, 0.5);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setImpactType(obstacle,
            ImpactType.GROUP);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setImpactGroupId(obstacle,
            ImpactGroup.SOLDIER);

        session.getCapabilityBundle().registerUnit(mover);
        session.getCapabilityBundle().registerUnit(obstacle);

        assertTrue(session.spaceService().isDynamicBlockedAt(0, 0, mover.getObjectId()));

        session.getCapabilityBundle().unregisterUnit(mover.getObjectId(), "test-end");
        session.getCapabilityBundle().unregisterUnit(obstacle.getObjectId(), "test-end");
    }

    @Test
    @DisplayName("碰撞半径：使用配置覆盖半径参与判定")
    void collisionRadius_usesConfiguredRadius() {
        BattleSession session = BattleSessions.create(1L, "dyn-collision-3");

        TestUnit mover = new TestUnit(12001L, GameObjectType.HERO, GameObjectCamp.CAMP_1);
        mover.setPosX(0);
        mover.setPosZ(0);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setCollisionRadius(mover, 0.10);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setImpactType(mover, ImpactType.ALL);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setImpactGroupId(mover,
            ImpactGroup.HERO);

        TestUnit obstacle = new TestUnit(12002L, GameObjectType.SOLDIER, GameObjectCamp.CAMP_2);
        obstacle.setPosX(0.25);
        obstacle.setPosZ(0);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setCollisionRadius(obstacle, 0.10);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setImpactType(obstacle, ImpactType.ALL);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setImpactGroupId(obstacle,
            ImpactGroup.SOLDIER);

        session.getCapabilityBundle().registerUnit(mover);
        session.getCapabilityBundle().registerUnit(obstacle);

        // r=0.10+0.10=0.20，距离=0.25 => 不碰撞
        assertFalse(session.spaceService().isDynamicBlockedAt(0, 0, mover.getObjectId()));

        // 增大 mover 半径：r=0.20+0.10=0.30，距离=0.25 => 碰撞
        new GameUnitWriteDao(new SkillStateAccessImpl()).setCollisionRadius(mover, 0.20);
        assertTrue(session.spaceService().isDynamicBlockedAt(0, 0, mover.getObjectId()));

        session.getCapabilityBundle().unregisterUnit(mover.getObjectId(), "test-end");
        session.getCapabilityBundle().unregisterUnit(obstacle.getObjectId(), "test-end");
    }
}
