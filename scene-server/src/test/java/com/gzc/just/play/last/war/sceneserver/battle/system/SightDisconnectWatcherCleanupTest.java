package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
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

@DisplayName("视野 AOI：断线 watcher 清理与重连恢复")
class SightDisconnectWatcherCleanupTest {

    static class TestGameUnit extends GameUnit {
        protected TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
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
    @DisplayName("断线 watcher 不应在下一帧被 tick 自动补回，重连重建后才恢复可见集")
    void disconnectedWatcherShouldStayOutOfAoiUntilReconnectRebuild() throws Exception {
        BattleSession session = BattleSessions.create(15L, "disconnect-watcher-cleanup");

        long p1 = 501L;
        long h1 = 8001L;
        long p2 = 502L;
        long h2 = 8002L;
        long npcGuid = 9001L;

        Map<Long, List<GSToGC.GOAppear>> appears = new HashMap<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear_VALUE) {
                try {
                    GSToGC.GOAppear msg = GSToGC.GOAppear.parseFrom(payload);
                    appears.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
            return true;
        });

        TestGameUnit hero1 = new TestGameUnit(h1, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10);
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

        TestGameUnit npc = new TestGameUnit(npcGuid, GameObjectType.NPC, GameObjectCamp.CAMP_2, 1000, 0, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(npc).initialize(npc);
        npc.setVisible(true);
        npc.setActive(true);
        npc.setPosX(10);
        npc.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(p1, h1);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(p2, h2);
        session.getCapabilityBundle().registerUnit(hero1);
        session.getCapabilityBundle().registerUnit(hero2);
        session.getCapabilityBundle().registerUnit(npc);

        SightSystem sightSystem = session.getCapabilityBundle().getSightSystem();
        long t0 = 1000L;
        sightSystem.tick(t0,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        Set<Long> watchersBeforeDisconnect = sightSystem.getWatchersForObject(npcGuid);
        assertTrue(watchersBeforeDisconnect.contains(p2), "断线前 watcher 应在可见对象索引中");

        sightSystem.onPlayerDisconnected(p2);
        Set<Long> watchersAfterDisconnect = sightSystem.getWatchersForObject(npcGuid);
        assertFalse(watchersAfterDisconnect.contains(p2), "断线时应立即从 AOI watcher 索引移除");

        appears.remove(p2);
        long t1 = 1300L;
        sightSystem.tick(t1,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        Set<Long> watchersAfterOfflineTick = sightSystem.getWatchersForObject(npcGuid);
        assertFalse(watchersAfterOfflineTick.contains(p2), "断线 watcher 不应在下一帧被 tick 自动补回");
        assertFalse(appears.containsKey(p2), "断线 watcher 不应继续收到新的 GOAppear");

        appears.remove(p2);
        sightSystem.rebuildWatcherVisibilityForReconnect(
            p2,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        Set<Long> watchersAfterReconnect = sightSystem.getWatchersForObject(npcGuid);
        assertTrue(watchersAfterReconnect.contains(p2), "重连重建后 watcher 应重新进入 AOI 索引");

        HashSet<Long> appearedAfterReconnect = new HashSet<>();
        List<GSToGC.GOAppear> p2Msgs = appears.get(p2);
        if (p2Msgs != null) {
            for (GSToGC.GOAppear msg : p2Msgs) {
                for (GSToGC.GOAppear.AppearInfo info : msg.getInfoList()) {
                    appearedAfterReconnect.add(info.getObjguid());
                }
            }
        }
        assertTrue(appearedAfterReconnect.contains(npcGuid), "重连重建后应给 watcher 补发当前可见对象");
    }

    @Test
    @DisplayName("断线 SPECIAL watcher 不应被即时 seed 回专用 sight 容器，重连后才恢复")
    void disconnectedSpecialWatcherShouldNotBeSeededBackBySpecialObjects() {
        BattleSession session = BattleSessions.create(16L, "disconnect-special-seed");

        long p1 = 601L;
        long h1 = 9001L;
        long p2 = 602L;
        long h2 = 9002L;
        int specialGroup = 9301;

        Set<Long> rangeReceivers = new HashSet<>();
        Set<Long> leadingReceivers = new HashSet<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRange_VALUE) {
                rangeReceivers.add(guid);
            } else if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE) {
                leadingReceivers.add(guid);
            }
            return true;
        });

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

        session.getCapabilityBundle().bindPlayerHeroObjGuid(p1, h1);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(p2, h2);
        session.getCapabilityBundle().registerUnit(hero1);
        session.getCapabilityBundle().registerUnit(hero2);

        SightSystem sightSystem = session.getCapabilityBundle().getSightSystem();
        sightSystem.bindWatcherToSpecialSight(p1, specialGroup);
        sightSystem.onPlayerDisconnected(p1);

        long rangeObjGuid = session.notifySkillModelRangeInSpecialSight(
            specialGroup,
            h2,
            78011,
            88011,
            new Vector3(1, 0, 0),
            new Position(10_000, 0, 0));
        long specialObjGuid = sightSystem.registerOrUpdateSpecialLevelObjectModel(
            specialGroup,
            70011,
            99011,
            new Position(10_000, 0, 0));

        assertTrue(rangeObjGuid > 0);
        assertTrue(specialObjGuid > 0);
        assertFalse(rangeReceivers.contains(p1), "断线 SPECIAL watcher 不应收到即时 RangeEffect seed");

        sightSystem.aoiSendToVisibleWatchers(
            specialObjGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE,
            dummyLeadingMsg(specialObjGuid));
        assertFalse(leadingReceivers.contains(p1), "断线 SPECIAL watcher 不应被 scoped level object 重新种回可见索引");

        rangeReceivers.clear();
        leadingReceivers.clear();
        sightSystem.rebuildWatcherVisibilityForReconnect(
            p1,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        assertTrue(rangeReceivers.contains(p1), "重连重建后，SPECIAL watcher 应重新收到已有 Range 的可见补齐");

        leadingReceivers.clear();
        sightSystem.aoiSendToVisibleWatchers(
            specialObjGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE,
            dummyLeadingMsg(specialObjGuid));
        assertTrue(leadingReceivers.contains(p1), "重连重建后，SPECIAL watcher 应重新可见 scoped level object");

        sightSystem.unregisterSpecialLevelObjectModel(specialGroup, 99011);
        session.getCapabilityBundle().getNotifyService().notifySkillModelRangeEndInSpecialSight(specialGroup, h2,
            88011);
        session.getCapabilityBundle().unregisterUnit(h1, "end");
        session.getCapabilityBundle().unregisterUnit(h2, "end");
    }

    @Test
    @DisplayName("watcher 断线后，应清理其可见集和 SPECIAL 绑定")
    void testWatcherCleanupOnOffline() {
        BattleSession session = BattleSessions.create(17L, "watcher-offline-cleanup");

        long p1 = 701L;
        long h1 = 7001L;
        long npcGuid = 9001L;

        Map<Long, List<GSToGC.GOAppear>> appears = new HashMap<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear_VALUE) {
                try {
                    GSToGC.GOAppear msg = GSToGC.GOAppear.parseFrom(payload);
                    appears.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
            return true;
        });

        TestGameUnit hero = new TestGameUnit(h1, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(hero).initialize(hero);
        hero.setVisible(true);
        hero.setActive(true);
        hero.setPosX(0);
        hero.setPosZ(0);

        TestGameUnit npc = new TestGameUnit(npcGuid, GameObjectType.NPC, GameObjectCamp.CAMP_1, 1000, 0, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(npc).initialize(npc);
        npc.setVisible(true);
        npc.setActive(true);
        npc.setPosX(10);
        npc.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(p1, h1);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(npc);

        SightSystem sightSystem = session.getCapabilityBundle().getSightSystem();
        long t0 = 1000L;
        sightSystem.tick(t0,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        // p1 在线时应该能看到 npc
        Set<Long> watchersBefore = sightSystem.getWatchersForObject(npcGuid);
        assertTrue(watchersBefore.contains(p1), "在线 watcher 应能看到 npc");

        // 模拟断线
        sightSystem.onPlayerDisconnected(p1);
        Set<Long> watchersAfter = sightSystem.getWatchersForObject(npcGuid);
        assertFalse(watchersAfter.contains(p1), "断线后 watcher 应从可见集移除");

        sightSystem.rebuildWatcherVisibilityForReconnect(
            p1,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        // 重连后应恢复可见集
        Set<Long> watchersAfterReconnect = sightSystem.getWatchersForObject(npcGuid);
        assertTrue(watchersAfterReconnect.contains(p1), "重连后 watcher 应恢复可见集");

        session.getCapabilityBundle().unregisterUnit(h1, "end");
    }
}
