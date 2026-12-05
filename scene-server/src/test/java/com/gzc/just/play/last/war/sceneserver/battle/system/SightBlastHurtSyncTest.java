package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.world.TestBundles;
import com.gzc.just.play.last.war.sceneserver.battle.world.TestCapabilitySource;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitUtils;

@DisplayName("视野 AOI：NotifyBlastHurt 仅发给可见 watcher")
class SightBlastHurtSyncTest {

    static class TestGameUnit extends GameUnit {
        public TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
            int maxHealth, int maxMana, double attack, double defense, double speed) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed);
        }

        public TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
            int maxHealth, int maxMana, double attack, double defense, double speed,
            BattleSession session) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed,
                TestBundles.from(new TestCapabilitySource(session)));
        }

    }

    @Test
    @DisplayName("NotifyBlastHurt：暴击且目标在视野内时应收到；离开视野后不应收到")
    void shouldSendBlastHurtOnlyToVisibleWatchers() throws Exception {
        BattleSession session = BattleSessions.create(11L, "blast");

        long playerGuid = 101L;
        long heroGuid = 1001L;
        long targetGuid = 2001L;

        Map<Long, List<GSToGC.NotifyBlastHurt>> received = new HashMap<>();

        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyBlastHurt_VALUE) {
                try {
                    GSToGC.NotifyBlastHurt msg = GSToGC.NotifyBlastHurt.parseFrom(payload);
                    received.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
            return true;
        });

        // 观察者英雄
        TestGameUnit hero =
            new TestGameUnit(heroGuid, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10, session);
        GameUnitUtils.getCombatAccess(hero).initialize(hero);
        hero.setVisible(true);
        hero.setActive(true);
        hero.setPosX(0);
        hero.setPosZ(0);

        // 目标英雄
        TestGameUnit target =
            new TestGameUnit(targetGuid, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10, session);
        GameUnitUtils.getCombatAccess(target).initialize(target);
        target.setVisible(true);
        target.setActive(true);
        target.setPosX(10);
        target.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(target);

        // tick 建立可见性
        long t0 = 1000;
        session.getCapabilityBundle().getSightSystem().tick(t0,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        received.clear();

        // 触发一次“暴击扣血”
        GameUnitUtils.getCombatAccess(target).takeFinalDamageWithPassive(target, 100, hero, true, true, 100, t0);

        List<GSToGC.NotifyBlastHurt> msgs = received.get(playerGuid);
        assertNotNull(msgs);
        assertTrue(msgs.stream().anyMatch(m -> m.getGuid() == targetGuid && m.getBlasthp() == 100));

        // 移出视野
        received.clear();
        hero.setPosX(10000);
        hero.setPosZ(0);

        long t1 = 1600;
        session.getCapabilityBundle().getSightSystem().tick(t1,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        // 再触发一次暴击扣血：不应发送给该 player
        GameUnitUtils.getCombatAccess(target).takeFinalDamageWithPassive(target, 10, hero, true, true, 10, t1);

        List<GSToGC.NotifyBlastHurt> msgs2 = received.get(playerGuid);
        assertTrue(msgs2 == null || msgs2.isEmpty(), "Expect no NotifyBlastHurt when target is not visible");
    }
}
