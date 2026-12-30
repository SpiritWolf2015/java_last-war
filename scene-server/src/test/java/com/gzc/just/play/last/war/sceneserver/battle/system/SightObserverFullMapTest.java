package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

@DisplayName("视野 AOI：OB 全图视野")
class SightObserverFullMapTest {

    static class TestGameUnit extends GameUnit {
        public TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
            int maxHealth, int maxMana, double attack, double defense, double speed) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed);
        }

    }

    @Test
    @DisplayName("OB watcher：即使距离很远也应收到 GOAppear")
    void obWatcherShouldSeeFarObjects() throws Exception {
        BattleSession session = BattleSessions.create(11L, "ob-full-map");

        long obPlayer = 901L;

        // OB 没有可控英雄：heroObjGuid=0
        session.getCapabilityBundle().bindPlayerHeroObjGuid(obPlayer, 0L);
        session.getCapabilityBundle().setPlayerObserver(obPlayer, true);

        long farNpcGuid = 2001L;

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

        // 一个离得非常远的对象：非 OB 理论上不可见
        TestGameUnit farNpc =
            new TestGameUnit(farNpcGuid, GameObjectType.NPC, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(farNpc).initialize(farNpc);
        farNpc.setVisible(true);
        farNpc.setActive(true);
        farNpc.setPosX(10000);
        farNpc.setPosZ(0);

        session.getCapabilityBundle().registerUnit(farNpc);

        long t0 = 1000;
        session.getCapabilityBundle().getSightSystem().tick(t0,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        HashSet<Long> appearedToOb = new HashSet<>();
        List<GSToGC.GOAppear> msgs = appears.get(obPlayer);
        if (msgs != null) {
            for (GSToGC.GOAppear m : msgs) {
                for (GSToGC.GOAppear.AppearInfo info : m.getInfoList()) {
                    appearedToOb.add(info.getObjguid());
                }
            }
        }

        assertTrue(appearedToOb.contains(farNpcGuid), "OB watcher 应能看到远距离对象（全图视野）");

        session.getCapabilityBundle().unregisterUnit(farNpcGuid, "end");
    }
}
