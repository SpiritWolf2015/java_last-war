package com.gzc.just.play.last.war.sceneserver.battle.target;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("TargetSelectionService：锁敌与仇恨选敌")
class TargetSelectionServiceTest {

    private final TargetSelectionService targetSelectionService = new TargetSelectionService(new DefaultHatePolicy());

    private static final class TestSession extends BattleSession {
        private TestSession(long battleId, String battleName) {
            super(battleId, battleName);
        }
    }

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

        @Override
        protected void checkDeadState() {
            if (getCurrentHealth() <= 0 && !isDead()) {
                die();
            }
        }

        @Override
        public boolean isHero() {
            return hero;
        }

        @Override
        public boolean isSoldier() {
            return soldier;
        }

        @Override
        public boolean isNPC() {
            return npc;
        }
    }

    @Test
    @DisplayName("存在有效锁定目标时应直接返回锁定目标")
    void shouldPreferValidLockedTarget() {
        TestSession session = new TestSession(30001L, "target-lock-priority");
        long playerGuid = 701L;
        Hero attacker = new Hero(1701L, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0);
        attacker.setPosition(new Position(0, 0, 0));
        Hero lockedHero = new Hero(2701L, 9001L, 2, "EH", "e", GameObjectCamp.CAMP_2, 1000, 0);
        lockedHero.setPosition(new Position(30, 0, 0));
        TestUnit nearSoldier = new TestUnit(2801L, GameObjectType.SOLDIER, GameObjectCamp.CAMP_2, 1000, false, true, false);
        nearSoldier.setPosition(new Position(5, 0, 0));

        session.registerUnit(attacker);
        session.registerUnit(lockedHero);
        session.registerUnit(nearSoldier);
        session.setLockedTarget(playerGuid, lockedHero.getObjectId());

        long resolved = targetSelectionService.resolveAttackTargetObjGuid(session, attacker, playerGuid);
        assertEquals(lockedHero.getObjectId(), resolved);
    }

    @Test
    @DisplayName("无锁定目标时应按仇恨优先级而非仅按距离选敌")
    void shouldPreferLowerHateValueBeforeDistance() {
        TestSession session = new TestSession(30002L, "target-hate-priority");
        long playerGuid = 702L;
        Hero attacker = new Hero(1702L, playerGuid, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0);
        attacker.setPosition(new Position(0, 0, 0));

        Hero engagedEnemyHero = new Hero(2702L, 9002L, 2, "EH", "e", GameObjectCamp.CAMP_2, 1000, 0);
        engagedEnemyHero.setPosition(new Position(25, 0, 0));
        engagedEnemyHero.setCurrentAttackerObjGuid(attacker.getObjectId());

        TestUnit nearBuilding = new TestUnit(2802L, GameObjectType.BUILDING, GameObjectCamp.CAMP_2, 2000, false, false, true);
        nearBuilding.setPosition(new Position(5, 0, 0));

        session.registerUnit(attacker);
        session.registerUnit(engagedEnemyHero);
        session.registerUnit(nearBuilding);

        long resolved = targetSelectionService.resolveAttackTargetObjGuid(session, attacker, playerGuid);
        assertEquals(engagedEnemyHero.getObjectId(), resolved);
    }
}
