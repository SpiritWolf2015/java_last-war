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
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

@DisplayName("视野 AOI：SPECIAL sightKey 对可广播效果对象（Range）路由")
class SightSpecialRangeRoutingTest {

    static class TestGameUnit extends GameUnit {
        public TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
            int maxHealth, int maxMana, double attack, double defense, double speed) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed);
        }

    }

    @Test
    @DisplayName("SPECIAL Range：RangeEffect/Leading 广播都应按专用 sightKey 路由")
    void specialRangeShouldRouteBroadcastsBySpecialSightKey() {
        BattleSession session = BattleSessions.create(62L, "sight-special-range-routing");

        long p1 = 601L;
        long h1 = 6001L;

        long p2 = 602L;
        long h2 = 6002L;

        int specialGroup = 9101;
        int effectId = 78001;
        int uniqueId = 88001;

        Set<Long> rangeReceivers = new HashSet<>();
        Set<Long> leadingReceivers = new HashSet<>();
        Set<Long> rangeEndReceivers = new HashSet<>();

        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRange_VALUE) {
                rangeReceivers.add(guid);
            } else if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE) {
                leadingReceivers.add(guid);
            } else if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRangeEnd_VALUE) {
                rangeEndReceivers.add(guid);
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

        session.getCapabilityBundle().getSightSystem().bindWatcherToSpecialSight(p1, specialGroup);

        long rangeObjGuid = session.notifySkillModelRangeInSpecialSight(
            specialGroup,
            h2,
            effectId,
            uniqueId,
            new Vector3(1, 0, 0),
            new Position(10_000, 0, 0));

        assertTrue(rangeObjGuid > 0);
        assertTrue(rangeReceivers.contains(p1), "SPECIAL 分组 watcher 应收到 RangeEffect");
        assertFalse(rangeReceivers.contains(p2), "未绑定 SPECIAL 分组 watcher 不应收到 RangeEffect");

        session.notifySkillModelLeadingByAnchor(
            rangeObjGuid,
            rangeObjGuid,
            1,
            1,
            0,
            0);

        assertTrue(leadingReceivers.contains(p1), "SPECIAL 分组 watcher 应收到锚定在 Range 上的 Leading 广播");
        assertFalse(leadingReceivers.contains(p2), "未绑定 SPECIAL 分组 watcher 不应收到锚定在 Range 上的 Leading 广播");

        rangeReceivers.clear();
        leadingReceivers.clear();

        session.getCapabilityBundle().getSightSystem().bindWatcherToSpecialSight(p2, specialGroup);

        int uniqueId2 = uniqueId + 1;
        long rangeObjGuid2 = session.notifySkillModelRangeInSpecialSight(
            specialGroup,
            h2,
            effectId,
            uniqueId2,
            new Vector3(1, 0, 0),
            new Position(10_000, 0, 0));

        assertTrue(rangeObjGuid2 > 0);
        assertTrue(rangeReceivers.contains(p2), "新绑定到 SPECIAL 分组的 watcher 应收到新 RangeEffect");

        session.notifySkillModelLeadingByAnchor(
            rangeObjGuid2,
            rangeObjGuid2,
            1,
            1,
            0,
            0);

        assertTrue(leadingReceivers.contains(p2), "新绑定到 SPECIAL 分组的 watcher 应收到锚定在 Range 上的 Leading 广播");

        session.getCapabilityBundle().getNotifyService().notifySkillModelRangeEndInSpecialSight(specialGroup, h2,
            uniqueId2);
        assertTrue(rangeEndReceivers.contains(p2), "SPECIAL 分组 watcher 应收到 RangeEnd");

        session.getCapabilityBundle().unregisterUnit(h1, "end");
        session.getCapabilityBundle().unregisterUnit(h2, "end");
    }
}
