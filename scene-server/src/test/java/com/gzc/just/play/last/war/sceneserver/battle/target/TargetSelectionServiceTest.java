package com.gzc.just.play.last.war.sceneserver.battle.target;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;

@DisplayName("TargetSelectionService：普攻只认锁定目标（对齐 C++ CheckAttackTarget）")
class TargetSelectionServiceTest {

    private final TargetSelectionService targetSelectionService =
        new TargetSelectionService(new DefaultHatePolicy(), new CampRelationService(
        new ProcessGameObjectCampQueryDao()));

    private static final double SCAN_RANGE = 60.0;

    private static final class TestUnit extends GameUnit {

        private final boolean hero;

        private final boolean soldier;

        private final boolean npc;

        private TestUnit(long objectId,
            GameObjectType type,
            GameObjectCamp camp,
            int maxHealth,
            boolean hero,
            boolean soldier,
            boolean npc) {
            super(objectId, type, camp, maxHealth, 0, 0, 0, 0);
            this.hero = hero;
            this.soldier = soldier;
            this.npc = npc;
        }

        public boolean isHero() {
            return hero;
        }

        public boolean isSoldier() {
            return soldier;
        }

        public boolean isNPC() {
            return npc;
        }
    }

    @Test
    @DisplayName("存在有效锁定目标时应直接返回锁定目标")
    void shouldPreferValidLockedTarget() {
        BattleSession session = BattleSessions.create(30001L, "target-lock-priority");
        long playerGuid = 701L;
        Hero attacker = new Hero(1701L, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(attacker,
            new Position(0, 0, 0));
        Hero lockedHero = new Hero(2701L, 9001L, 2, "EH", "e", GameObjectCamp.CAMP_2, 1000, 0);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(lockedHero,
            new Position(30, 0, 0));
        TestUnit nearSoldier =
            new TestUnit(2801L, GameObjectType.SOLDIER, GameObjectCamp.CAMP_2, 1000, false, true, false);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(nearSoldier,
            new Position(5, 0, 0));

        session.getCapabilityBundle().registerUnit(attacker);
        session.getCapabilityBundle().registerUnit(lockedHero);
        session.getCapabilityBundle().registerUnit(nearSoldier);
        // 锁定目标已随单位存储：需先绑定玩家与英雄，对齐 C++ AskLockTar 的 eEC_NullHero 前置校验
        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, attacker.getObjectId());
        session.getCapabilityBundle().setLockedTarget(playerGuid, lockedHero.getObjectId());

        long resolved = targetSelectionService.resolveAttackTargetObjGuid(
            session.getCapabilityBundle(), session.getCapabilityBundle(),
            session.getCapabilityBundle(), attacker, playerGuid);
        assertEquals(lockedHero.getObjectId(), resolved);
    }

    @Test
    @DisplayName("无锁定目标时应返回 0，不做半径内自动索敌")
    void shouldReturnZeroWhenNoLockedTarget() {
        BattleSession session = BattleSessions.create(30002L, "target-no-lock");
        long playerGuid = 702L;
        Hero attacker = new Hero(1702L, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(attacker,
            new Position(0, 0, 0));

        Hero engagedEnemyHero = new Hero(2702L, 9002L, 2, "EH", "e", GameObjectCamp.CAMP_2, 1000, 0);
        new GameObjectService(new ProcessGameObjectQueryDao(),
            new GameObjectWriteDao(), BattleValueFactoryServices.DAO).setPosition(engagedEnemyHero,
                new Position(25, 0, 0));
        engagedEnemyHero.setCurrentAttackerObjGuid(attacker.getObjectId());

        TestUnit nearBuilding =
            new TestUnit(2802L, GameObjectType.BUILDING, GameObjectCamp.CAMP_2, 2000, false, false, true);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(nearBuilding,
            new Position(5, 0, 0));

        session.getCapabilityBundle().registerUnit(attacker);
        session.getCapabilityBundle().registerUnit(engagedEnemyHero);
        session.getCapabilityBundle().registerUnit(nearBuilding);

        long resolved = targetSelectionService.resolveAttackTargetObjGuid(
            session.getCapabilityBundle(), session.getCapabilityBundle(),
            session.getCapabilityBundle(), attacker, playerGuid);
        assertEquals(0L, resolved, "C++ CheckAttackTarget 要求锁定目标 >= 1，范围内有敌人也不应自动索敌");
    }

    @Test
    @DisplayName("锁定目标已死亡时应返回 0")
    void shouldReturnZeroWhenLockedTargetDead() {
        BattleSession session = BattleSessions.create(30003L, "target-locked-dead");
        long playerGuid = 703L;
        Hero attacker = new Hero(1703L, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(attacker,
            new Position(0, 0, 0));

        Hero lockedHero = new Hero(2703L, 9003L, 2, "EH", "e", GameObjectCamp.CAMP_2, 1000, 0);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(lockedHero,
            new Position(30, 0, 0));

        session.getCapabilityBundle().registerUnit(attacker);
        session.getCapabilityBundle().registerUnit(lockedHero);
        session.getCapabilityBundle().setLockedTarget(playerGuid, lockedHero.getObjectId());

        QuerySupport.unitQuery().getCombatAccess(lockedHero).die(lockedHero);

        assertEquals(0L, targetSelectionService.resolveAttackTargetObjGuid(
            session.getCapabilityBundle(), session.getCapabilityBundle(),
            session.getCapabilityBundle(), attacker, playerGuid));
    }

    @Test
    @DisplayName("锁定目标不可攻击（友军）时应返回 0")
    void shouldReturnZeroWhenLockedTargetNotEnemy() {
        BattleSession session = BattleSessions.create(30004L, "target-locked-ally");
        long playerGuid = 704L;
        Hero attacker = new Hero(1704L, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(attacker,
            new Position(0, 0, 0));

        Hero allyHero = new Hero(2704L, 9004L, 5, "AH", "a", GameObjectCamp.CAMP_1, 1000, 0);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(allyHero,
            new Position(20, 0, 0));

        session.getCapabilityBundle().registerUnit(attacker);
        session.getCapabilityBundle().registerUnit(allyHero);
        session.getCapabilityBundle().setLockedTarget(playerGuid, allyHero.getObjectId());

        assertEquals(0L, targetSelectionService.resolveAttackTargetObjGuid(
            session.getCapabilityBundle(), session.getCapabilityBundle(),
            session.getCapabilityBundle(), attacker, playerGuid));
    }

    @Test
    @DisplayName("锁定目标已不在战场时应返回 0")
    void shouldReturnZeroWhenLockedTargetMissing() {
        BattleSession session = BattleSessions.create(30005L, "target-locked-missing");
        long playerGuid = 705L;
        Hero attacker = new Hero(1705L, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(attacker,
            new Position(0, 0, 0));

        session.getCapabilityBundle().registerUnit(attacker);
        session.getCapabilityBundle().setLockedTarget(playerGuid, 990705L);

        assertEquals(0L, targetSelectionService.resolveAttackTargetObjGuid(
            session.getCapabilityBundle(), session.getCapabilityBundle(),
            session.getCapabilityBundle(), attacker, playerGuid));
    }

    @Test
    @DisplayName("机器人索敌：应按仇恨优先级而非仅按距离选敌")
    void robotAcquireShouldPreferLowerHateValueBeforeDistance() {
        BattleSession session = BattleSessions.create(30006L, "robot-acquire-hate-priority");
        long playerGuid = 706L;
        Hero attacker = new Hero(1706L, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(attacker,
            new Position(0, 0, 0));

        Hero engagedEnemyHero = new Hero(2706L, 9006L, 2, "EH", "e", GameObjectCamp.CAMP_2, 1000, 0);
        new GameObjectService(new ProcessGameObjectQueryDao(),
            new GameObjectWriteDao(), BattleValueFactoryServices.DAO).setPosition(engagedEnemyHero,
                new Position(25, 0, 0));
        engagedEnemyHero.setCurrentAttackerObjGuid(attacker.getObjectId());

        TestUnit nearBuilding =
            new TestUnit(2806L, GameObjectType.BUILDING, GameObjectCamp.CAMP_2, 2000, false, false, true);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(nearBuilding,
            new Position(5, 0, 0));

        session.getCapabilityBundle().registerUnit(attacker);
        session.getCapabilityBundle().registerUnit(engagedEnemyHero);
        session.getCapabilityBundle().registerUnit(nearBuilding);

        long resolved = targetSelectionService.findNearestEnemyByHate(
            session.getCapabilityBundle(), attacker, SCAN_RANGE);
        assertEquals(engagedEnemyHero.getObjectId(), resolved);
    }

    @Test
    @DisplayName("机器人索敌：范围内无候选时应返回 0")
    void robotAcquireShouldReturnZeroWhenNoCandidateInRange() {
        BattleSession session = BattleSessions.create(30007L, "robot-acquire-out-of-range");
        long playerGuid = 707L;
        Hero attacker = new Hero(1707L, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(attacker,
            new Position(0, 0, 0));

        Hero farEnemyHero = new Hero(2707L, 9007L, 2, "EH", "e", GameObjectCamp.CAMP_2, 1000, 0);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(farEnemyHero,
            new Position(500, 0, 0));

        session.getCapabilityBundle().registerUnit(attacker);
        session.getCapabilityBundle().registerUnit(farEnemyHero);

        assertEquals(0L,
            targetSelectionService.findNearestEnemyByHate(session.getCapabilityBundle(),
            attacker, SCAN_RANGE));
    }
}
