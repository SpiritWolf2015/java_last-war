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

@DisplayName("视野 AOI：非 CAMP/OB 的专用 sightKey 最小闭环")
class SightSpecialKeyScopedVisibilityTest {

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
    @DisplayName("SPECIAL sightKey：仅分组 watcher 可见，动态绑定/解绑后可见性应立即收敛")
    void specialSightKeyShouldControlScopedLevelObjectVisibility() {
        BattleSession session = BattleSessions.create(61L, "sight-special-key-scoped");

        long p1 = 501L;
        long h1 = 5001L;

        long p2 = 502L;
        long h2 = 5002L;

        int specialGroup = 9001;
        int uniqueId = 9901;

        Set<Long> received = new HashSet<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE) {
                received.add(guid);
            }
            return true;
        });

        session.getCapabilityBundle().bindPlayerHeroObjGuid(p1, h1);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(p2, h2);

        TestGameUnit hero1 = new TestGameUnit(h1, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(hero1).initialize(hero1);
        hero1.setVisible(true);
        hero1.setActive(true);
        hero1.setPosX(0);
        hero1.setPosZ(0);

        TestGameUnit hero2 = new TestGameUnit(h2, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(hero2).initialize(hero2);
        hero2.setVisible(true);
        hero2.setActive(true);
        hero2.setPosX(0);
        hero2.setPosZ(0);

        session.getCapabilityBundle().registerUnit(hero1);
        session.getCapabilityBundle().registerUnit(hero2);

        // 仅 p1 绑定到 SPECIAL 分组。
        session.getCapabilityBundle().getSightSystem().bindWatcherToSpecialSight(p1, specialGroup);

        long specialObjGuid = session.getCapabilityBundle().getSightSystem().registerOrUpdateSpecialLevelObjectModel(
            specialGroup,
            /*objectId=*/70001,
            uniqueId,
            new Position(10_000, 0, 0));
        assertTrue(specialObjGuid > 0);

        long t0 = 1000;
        session.getCapabilityBundle().getSightSystem().tick(t0,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        session.getCapabilityBundle().getSightSystem().aoiSendToVisibleWatchers(
            specialObjGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE,
            dummyLeadingMsg(specialObjGuid));

        assertTrue(received.contains(p1), "SPECIAL 分组 watcher 应可见");
        assertFalse(received.contains(p2), "未绑定 SPECIAL 分组 watcher 不可见");

        // p2 加入同分组后，应立即可见。
        received.clear();
        session.getCapabilityBundle().getSightSystem().bindWatcherToSpecialSight(p2, specialGroup);

        long t1 = 1200;
        session.getCapabilityBundle().getSightSystem().tick(t1,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        session.getCapabilityBundle().getSightSystem().aoiSendToVisibleWatchers(
            specialObjGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE,
            dummyLeadingMsg(specialObjGuid));

        assertTrue(received.contains(p1));
        assertTrue(received.contains(p2));

        // p1 解绑后，应只剩 p2 可见。
        received.clear();
        session.getCapabilityBundle().getSightSystem().clearWatcherSpecialSight(p1);
        session.getCapabilityBundle().getSightSystem().bindWatcherToSpecialSight(p2, specialGroup);

        long t2 = 1400;

        session.getCapabilityBundle().getSightSystem().tick(t2,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        session.getCapabilityBundle().getSightSystem().aoiSendToVisibleWatchers(
            specialObjGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE,
            dummyLeadingMsg(specialObjGuid));

        assertFalse(received.contains(p1), "解绑后 watcher 不应继续可见");

        session.getCapabilityBundle().getSightSystem().unregisterSpecialLevelObjectModel(specialGroup, uniqueId);
        session.getCapabilityBundle().unregisterUnit(h1, "end");
        session.getCapabilityBundle().unregisterUnit(h2, "end");
    }

    @Test
    @DisplayName("LEVEL_OBJECT + SPECIAL sightKey：仅绑定分组的 watcher 可见")
    void testLevelObjectSpecialSightKeyVisibility() {
        BattleSession session = BattleSessions.create(62L, "sight-level-object-special-key");

        long p1 = 601L;
        long h1 = 6001L;

        long p2 = 602L;
        long h2 = 6002L;

        int specialGroup = 9100;
        int uniqueId = 9910;

        Set<Long> received = new HashSet<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE) {
                received.add(guid);
            }
            return true;
        });

        session.getCapabilityBundle().bindPlayerHeroObjGuid(p1, h1);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(p2, h2);

        TestGameUnit hero1 = new TestGameUnit(h1, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(hero1).initialize(hero1);
        hero1.setVisible(true);
        hero1.setActive(true);
        hero1.setPosX(0);
        hero1.setPosZ(0);

        TestGameUnit hero2 = new TestGameUnit(h2, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(hero2).initialize(hero2);
        hero2.setVisible(true);
        hero2.setActive(true);
        hero2.setPosX(0);
        hero2.setPosZ(0);

        session.getCapabilityBundle().registerUnit(hero1);
        session.getCapabilityBundle().registerUnit(hero2);

        // 创建绑定到 SPECIAL 分组的 LEVEL_OBJECT
        long specialObjGuid = session.getCapabilityBundle().getSightSystem().registerOrUpdateSpecialLevelObjectModel(
            specialGroup,
            /*objectId=*/71001,
            uniqueId,
            new Position(10_000, 0, 0));
        assertTrue(specialObjGuid > 0);

        // 仅 p1 绑定到 SPECIAL 分组
        session.getCapabilityBundle().getSightSystem().bindWatcherToSpecialSight(p1, specialGroup);

        long t0 = 1000;
        session.getCapabilityBundle().getSightSystem().tick(t0,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        session.getCapabilityBundle().getSightSystem().aoiSendToVisibleWatchers(
            specialObjGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE,
            dummyLeadingMsg(specialObjGuid));

        assertTrue(received.contains(p1), "绑定 SPECIAL 分组的 watcher 应可见");
        assertFalse(received.contains(p2), "未绑定的 watcher 不可见");

        // p2 加入分组后应立即可见
        received.clear();
        session.getCapabilityBundle().getSightSystem().bindWatcherToSpecialSight(p2, specialGroup);

        long t1 = 1200;
        session.getCapabilityBundle().getSightSystem().tick(t1,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        session.getCapabilityBundle().getSightSystem().aoiSendToVisibleWatchers(
            specialObjGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE,
            dummyLeadingMsg(specialObjGuid));

        assertTrue(received.contains(p1));
        assertTrue(received.contains(p2));

        session.getCapabilityBundle().getSightSystem().unregisterSpecialLevelObjectModel(specialGroup, uniqueId);
        session.getCapabilityBundle().unregisterUnit(h1, "end");
        session.getCapabilityBundle().unregisterUnit(h2, "end");
    }
}
