package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

@DisplayName("视野 AOI：虚拟对象对新 watcher 的快照补发")
class SightVirtualObjectNewWatcherTest {

    static class TestGameUnit extends GameUnit {
        public TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
            int maxHealth, int maxMana, double attack, double defense, double speed) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed);
        }

    }

    private static GSToGC.NotifySkillModelLeading dummyLeadingMsg(long guid) {
        return GSToGC.NotifySkillModelLeading.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading)
            .setGuid(guid)
            .setEffectid(1)
            .setUniqueid(1)
            .setState(0)
            .build();
    }

    @Test
    @DisplayName("LEVEL_OBJECT：先创建后加入新 watcher，新 watcher 也应能通过 AOI 定向收到")
    void levelObjectShouldBeVisibleToNewWatcherAfterJoin() {
        BattleSession session = BattleSessions.create(51L, "sight-virtual-level-object-new-watcher");

        long p1 = 401L;
        long h1 = 4001L;

        long p2 = 402L;
        long h2 = 4002L;

        Set<Long> received = new HashSet<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE) {
                received.add(guid);
            }
            return true;
        });

        session.getCapabilityBundle().bindPlayerHeroObjGuid(p1, h1);

        TestGameUnit hero1 = new TestGameUnit(h1, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(hero1).initialize(hero1);
        hero1.setVisible(true);
        hero1.setActive(true);
        hero1.setPosX(0);
        hero1.setPosZ(0);
        session.getCapabilityBundle().registerUnit(hero1);

        // 先创建一个 LEVEL_OBJECT（不依赖 seed，只用 tick 做可见性补齐）
        Position far = new Position(10_000, 0, 0);
        long levelObjGuid =
            session.getCapabilityBundle().getSightSystem().registerOrUpdateLevelObjectModel(/*objectId=*/50001,
                /*uniqueId=*/8001, far);
        assertTrue(levelObjGuid > 0);

        long t0 = 1000;
        session.getCapabilityBundle().getSightSystem().tick(t0,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        // 再加入新 watcher
        session.getCapabilityBundle().bindPlayerHeroObjGuid(p2, h2);
        TestGameUnit hero2 = new TestGameUnit(h2, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(hero2).initialize(hero2);
        hero2.setVisible(true);
        hero2.setActive(true);
        hero2.setPosX(0);
        hero2.setPosZ(0);
        session.getCapabilityBundle().registerUnit(hero2);

        long t1 = 1200;
        session.getCapabilityBundle().getSightSystem().tick(t1,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        session.getCapabilityBundle().getSightSystem().aoiSendToVisibleWatchers(levelObjGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE,
            dummyLeadingMsg(levelObjGuid));

        assertTrue(received.contains(p1), "已有 watcher 应可见");
        assertTrue(received.contains(p2), "新加入 watcher 也应可见");

        // 保险：移除后不应再收到
        received.clear();
        session.getCapabilityBundle().getSightSystem().unregisterLevelObjectModel(8001);
        long t2 = 1600;
        session.getCapabilityBundle().getSightSystem().tick(t2,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        session.getCapabilityBundle().getSightSystem().aoiSendToVisibleWatchers(levelObjGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE,
            dummyLeadingMsg(levelObjGuid));

        assertFalse(received.contains(p1));
        assertFalse(received.contains(p2));

        session.getCapabilityBundle().unregisterUnit(h1, "end");
        session.getCapabilityBundle().unregisterUnit(h2, "end");
    }

    @Test
    @DisplayName("TRAP：只对 owner 可见，同阵营其他玩家不可见")
    void testTrapOwnerOnlyVisibility() {
        BattleSession session = BattleSessions.create(52L, "sight-trap-owner-only");

        long ownerPlayer = 501L;
        long ownerHero = 5001L;
        long otherPlayer = 502L;
        long otherHero = 5002L;

        session.getCapabilityBundle().bindPlayerHeroObjGuid(ownerPlayer, ownerHero);

        TestGameUnit ownerUnit =
            new TestGameUnit(ownerHero, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(ownerUnit).initialize(ownerUnit);
        ownerUnit.setVisible(true);
        ownerUnit.setActive(true);
        ownerUnit.setPosX(0);
        ownerUnit.setPosZ(0);
        session.getCapabilityBundle().registerUnit(ownerUnit);

        // 同阵营其他玩家
        session.getCapabilityBundle().bindPlayerHeroObjGuid(otherPlayer, otherHero);
        TestGameUnit otherUnit =
            new TestGameUnit(otherHero, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(otherUnit).initialize(otherUnit);
        otherUnit.setVisible(true);
        otherUnit.setActive(true);
        otherUnit.setPosX(0);
        otherUnit.setPosZ(0);
        session.getCapabilityBundle().registerUnit(otherUnit);

        session.getCapabilityBundle().getSightSystem().tick(1000,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        // 创建 Trap（owner 是 ownerHero）
        Position trapPos = new Position(5, 0, 5);
        long trapGuid =
            session.getCapabilityBundle().getSightSystem().registerOrUpdateTrapModel(ownerHero, /*trapId=*/9001,
                /*uniqueId=*/9001, trapPos);
        assertTrue(trapGuid > 0, "trap 应创建成功");

        Set<Long> ownerReceived = new HashSet<>();
        Set<Long> otherReceived = new HashSet<>();
        session.setBattleUnicastOutbound((guid, msgId, payload) -> {
            if (msgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE) {
                if (guid == ownerPlayer) {
                    ownerReceived.add(guid);
                } else if (guid == otherPlayer) {
                    otherReceived.add(guid);
                }
            }
            return true;
        });

        session.getCapabilityBundle().getSightSystem().tick(1200,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        // 向 owner 下发 Leading（可见）
        session.getCapabilityBundle().getSightSystem().aoiSendToVisibleWatchers(trapGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE,
            dummyLeadingMsg(trapGuid));

        assertTrue(ownerReceived.contains(ownerPlayer), "owner 应能看到自己的 trap");
        assertFalse(otherReceived.contains(otherPlayer), "同阵营其他玩家不应看到 trap");

        session.getCapabilityBundle().unregisterUnit(ownerHero, "end");
        session.getCapabilityBundle().unregisterUnit(otherHero, "end");
    }

    @Test
    @DisplayName("TRAP：不同阵营玩家不可见")
    void testTrapCampVisibility() {
        BattleSession session = BattleSessions.create(53L, "sight-trap-camp-visibility");

        long ownerPlayer = 501L;
        long ownerHero = 5001L;
        long enemyPlayer = 502L;
        long enemyHero = 5002L;

        session.getCapabilityBundle().bindPlayerHeroObjGuid(ownerPlayer, ownerHero);

        TestGameUnit ownerUnit =
            new TestGameUnit(ownerHero, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(ownerUnit).initialize(ownerUnit);
        ownerUnit.setVisible(true);
        ownerUnit.setActive(true);
        ownerUnit.setPosX(0);
        ownerUnit.setPosZ(0);
        session.getCapabilityBundle().registerUnit(ownerUnit);

        // 不同阵营玩家
        session.getCapabilityBundle().bindPlayerHeroObjGuid(enemyPlayer, enemyHero);
        TestGameUnit enemyUnit =
            new TestGameUnit(enemyHero, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(enemyUnit).initialize(enemyUnit);
        enemyUnit.setVisible(true);
        enemyUnit.setActive(true);
        enemyUnit.setPosX(0);
        enemyUnit.setPosZ(0);
        session.getCapabilityBundle().registerUnit(enemyUnit);

        session.getCapabilityBundle().getSightSystem().tick(1000,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        // 创建 Trap
        Position trapPos = new Position(5, 0, 5);
        long trapGuid =
            session.getCapabilityBundle().getSightSystem().registerOrUpdateTrapModel(ownerHero, /*trapId=*/9002,
                /*uniqueId=*/9002, trapPos);
        assertTrue(trapGuid > 0);

        Set<Long> ownerReceived = new HashSet<>();
        Set<Long> enemyReceived = new HashSet<>();
        session.setBattleUnicastOutbound((guid, msgId, payload) -> {
            if (msgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE) {
                if (guid == ownerPlayer) {
                    ownerReceived.add(guid);
                } else if (guid == enemyPlayer) {
                    enemyReceived.add(guid);
                }
            }
            return true;
        });

        session.getCapabilityBundle().getSightSystem().tick(1200,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        session.getCapabilityBundle().getSightSystem().aoiSendToVisibleWatchers(trapGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE,
            dummyLeadingMsg(trapGuid));

        assertTrue(ownerReceived.contains(ownerPlayer), "owner 应能看到自己的 trap");
        assertFalse(enemyReceived.contains(enemyPlayer), "不同阵营玩家不应看到 trap");

        session.getCapabilityBundle().unregisterUnit(ownerHero, "end");
        session.getCapabilityBundle().unregisterUnit(enemyHero, "end");
    }

    @Test
    @DisplayName("PRIVATE_EFFECT：只对 owner 可见")
    void testPrivateEffectOwnerOnlyVisibility() {
        BattleSession session = BattleSessions.create(54L, "sight-private-effect-owner-only");

        long ownerPlayer = 501L;
        long ownerHero = 5001L;
        long otherPlayer = 502L;
        long otherHero = 5002L;

        session.getCapabilityBundle().bindPlayerHeroObjGuid(ownerPlayer, ownerHero);

        TestGameUnit ownerUnit =
            new TestGameUnit(ownerHero, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(ownerUnit).initialize(ownerUnit);
        ownerUnit.setVisible(true);
        ownerUnit.setActive(true);
        ownerUnit.setPosX(0);
        ownerUnit.setPosZ(0);
        session.getCapabilityBundle().registerUnit(ownerUnit);

        // 同阵营其他玩家
        session.getCapabilityBundle().bindPlayerHeroObjGuid(otherPlayer, otherHero);
        TestGameUnit otherUnit =
            new TestGameUnit(otherHero, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(otherUnit).initialize(otherUnit);
        otherUnit.setVisible(true);
        otherUnit.setActive(true);
        otherUnit.setPosX(0);
        otherUnit.setPosZ(0);
        session.getCapabilityBundle().registerUnit(otherUnit);

        session.getCapabilityBundle().getSightSystem().tick(1000,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        // 创建 Private Effect
        Position effectPos = new Position(5, 0, 5);
        long effectGuid = session.getCapabilityBundle().getSightSystem().registerOrUpdatePrivateEffectModel(ownerHero,
            /*effectId=*/95001,
            /*uniqueId=*/95001, effectPos);
        assertTrue(effectGuid > 0, "private effect 应创建成功");

        Set<Long> ownerReceived = new HashSet<>();
        Set<Long> otherReceived = new HashSet<>();
        session.setBattleUnicastOutbound((guid, msgId, payload) -> {
            if (msgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE) {
                if (guid == ownerPlayer) {
                    ownerReceived.add(guid);
                } else if (guid == otherPlayer) {
                    otherReceived.add(guid);
                }
            }
            return true;
        });

        session.getCapabilityBundle().getSightSystem().tick(1200,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        session.getCapabilityBundle().getSightSystem().aoiSendToVisibleWatchers(effectGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE,
            dummyLeadingMsg(effectGuid));

        assertTrue(ownerReceived.contains(ownerPlayer), "owner 应能看到自己的 private effect");
        assertFalse(otherReceived.contains(otherPlayer), "其他玩家不应看到 private effect");

        session.getCapabilityBundle().unregisterUnit(ownerHero, "end");
        session.getCapabilityBundle().unregisterUnit(otherHero, "end");
    }
}
