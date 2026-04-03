package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("视野 AOI：断线 watcher 清理与重连恢复")
class SightDisconnectWatcherCleanupTest {

    static class TestGameUnit extends GameUnit {
        protected TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
                               int maxHealth, int maxMana, double attack, double defense, double speed) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed);
        }

        @Override
        protected void checkDeadState() {
            // 测试桩
        }
    }

    @Test
    @DisplayName("断线 watcher 不应在下一帧被 tick 自动补回，重连重建后才恢复可见集")
    void disconnectedWatcherShouldStayOutOfAoiUntilReconnectRebuild() throws Exception {
        BattleSession session = new BattleSession(15L, "disconnect-watcher-cleanup");

        long p1 = 501L;
        long h1 = 8001L;
        long p2 = 502L;
        long h2 = 8002L;
        long npcGuid = 9001L;

        ConcurrentHashMap<Long, List<GSToGC.GOAppear>> appears = new ConcurrentHashMap<>();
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

        TestGameUnit hero1 = new TestGameUnit(h1, GameObjectType.HERO, GameObjectCamp.RED, 1000, 200, 10, 10, 10);
        hero1.initialize();
        hero1.setVisible(true);
        hero1.setActive(true);
        hero1.setPosX(0);
        hero1.setPosZ(0);

        TestGameUnit hero2 = new TestGameUnit(h2, GameObjectType.HERO, GameObjectCamp.RED, 1000, 200, 10, 10, 10);
        hero2.initialize();
        hero2.setVisible(true);
        hero2.setActive(true);
        hero2.setPosX(0);
        hero2.setPosZ(0);

        TestGameUnit npc = new TestGameUnit(npcGuid, GameObjectType.NPC, GameObjectCamp.BLUE, 1000, 0, 10, 10, 10);
        npc.initialize();
        npc.setVisible(true);
        npc.setActive(true);
        npc.setPosX(10);
        npc.setPosZ(0);

        session.bindPlayerHeroObjGuid(p1, h1);
        session.bindPlayerHeroObjGuid(p2, h2);
        session.registerUnit(hero1);
        session.registerUnit(hero2);
        session.registerUnit(npc);

        SightSystem sightSystem = session.getSightSystem();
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
}
