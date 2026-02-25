package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("视野 AOI：虚拟对象对新 watcher 的快照补发")
class SightVirtualObjectNewWatcherTest {

    static class TestGameUnit extends GameUnit {
        public TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
                            int maxHealth, int maxMana, double attack, double defense, double speed) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed);
        }

        @Override
        protected void checkDeadState() {
            // 测试实现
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
        BattleSession session = new BattleSession(51L, "sight-virtual-level-object-new-watcher");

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

        session.bindPlayerHeroObjGuid(p1, h1);

        TestGameUnit hero1 = new TestGameUnit(h1, GameObjectType.HERO, GameObjectCamp.BLUE, 1000, 200, 10, 10, 10);
        hero1.initialize();
        hero1.setVisible(true);
        hero1.setActive(true);
        hero1.setPosX(0);
        hero1.setPosZ(0);
        session.registerUnit(hero1);

        // 先创建一个 LEVEL_OBJECT（不依赖 seed，只用 tick 做可见性补齐）
        Position far = new Position(10_000, 0, 0);
        long levelObjGuid = session.getSightSystem().registerOrUpdateLevelObjectModel(/*objectId=*/50001, /*uniqueId=*/8001, far);
        assertTrue(levelObjGuid > 0);

        long t0 = 1000;
        session.getSightSystem().tick(t0,
                session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
                session.getUnitRegistry().getUnitsMap());

        // 再加入新 watcher
        session.bindPlayerHeroObjGuid(p2, h2);
        TestGameUnit hero2 = new TestGameUnit(h2, GameObjectType.HERO, GameObjectCamp.RED, 1000, 200, 10, 10, 10);
        hero2.initialize();
        hero2.setVisible(true);
        hero2.setActive(true);
        hero2.setPosX(0);
        hero2.setPosZ(0);
        session.registerUnit(hero2);

        long t1 = 1200;
        session.getSightSystem().tick(t1,
                session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
                session.getUnitRegistry().getUnitsMap());


        session.getSightSystem().aoiSendToVisibleWatchers(levelObjGuid,
                GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE,
                dummyLeadingMsg(levelObjGuid));

        assertTrue(received.contains(p1), "已有 watcher 应可见");
        assertTrue(received.contains(p2), "新加入 watcher 也应可见");

        // 保险：移除后不应再收到
        received.clear();
        session.getSightSystem().unregisterLevelObjectModel(8001);
        long t2 = 1600;
        session.getSightSystem().tick(t2,
                session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
                session.getUnitRegistry().getUnitsMap());

        session.getSightSystem().aoiSendToVisibleWatchers(levelObjGuid,
                GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE,
                dummyLeadingMsg(levelObjGuid));

        assertFalse(received.contains(p1));
        assertFalse(received.contains(p2));

        session.unregisterUnit(h1, "end");
        session.unregisterUnit(h2, "end");
    }
}
