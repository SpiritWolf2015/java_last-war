package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;


@DisplayName("视野 AOI：新 watcher 快照补发")
class SightNewWatcherSnapshotTest {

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

    @Test
    @DisplayName("非 fullUpdate tick：新 watcher 也应立即做一次全量检查并收到非敏感对象 Appear")
    void newWatcherShouldSeeNonSensitiveObjectsEvenWhenNotFullUpdate() throws Exception {
        BattleSession session = new BattleSession(11L, "new-watcher-snapshot");

        long p1 = 101L;
        long h1 = 1001L;

        long p2 = 102L;
        long h2 = 1002L;

        long npcGuid = 2001L;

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

        // 非敏感对象：静止 NPC（isSensitive=false）
        TestGameUnit npc = new TestGameUnit(npcGuid, GameObjectType.NPC, GameObjectCamp.BLUE, 1000, 200, 10, 10, 10);
        npc.initialize();
        npc.setVisible(true);
        npc.setActive(true);
        npc.setPosX(10);
        npc.setPosZ(0);

        session.bindPlayerHeroObjGuid(p1, h1);
        session.registerUnit(hero1);
        session.registerUnit(npc);

        // 第一次 tick：一定是 fullUpdate=true
        long t0 = 1000;
        session.getSightSystem().tick(t0,
                session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
                session.getUnitRegistry().getUnitsMap());

        // 加入新 watcher（p2），并在 <500ms 内再 tick：fullUpdate=false
        session.bindPlayerHeroObjGuid(p2, h2);
        session.registerUnit(hero2);

        appears.remove(p2);

        long t1 = 1200;
        session.getSightSystem().tick(t1,
                session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
                session.getUnitRegistry().getUnitsMap());

        HashSet<Long> appearedToP2 = new HashSet<>();
        List<GSToGC.GOAppear> msgs = appears.get(p2);
        if (msgs != null) {
            for (GSToGC.GOAppear m : msgs) {
                for (GSToGC.GOAppear.AppearInfo info : m.getInfoList()) {
                    appearedToP2.add(info.getObjguid());
                }
            }
        }

        assertTrue(appearedToP2.contains(npcGuid), "新 watcher 在非 fullUpdate tick 也应立即看到非敏感 NPC");

        session.unregisterUnit(h1, "end");
        session.unregisterUnit(h2, "end");
        session.unregisterUnit(npcGuid, "end");
    }

    @Test
    @DisplayName("新 watcher 进入视野时：Hero 应补发当前 NotifyHeroInfo 快照")
    void newWatcherShouldReceiveHeroInfoSnapshotForExistingHero() throws Exception {
        BattleSession session = new BattleSession(12L, "new-watcher-hero-info");

        long p1 = 201L;
        long h1 = 3001L;

        long p2 = 202L;
        long h2 = 3002L;

        ConcurrentHashMap<Long, List<GSToGC.GOAppear>> appears = new ConcurrentHashMap<>();
        ConcurrentHashMap<Long, List<GSToGC.NotifyHeroInfo>> heroInfos = new ConcurrentHashMap<>();

        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            try {
                if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear_VALUE) {
                    GSToGC.GOAppear msg = GSToGC.GOAppear.parseFrom(payload);
                    appears.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                } else if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroInfo_VALUE) {
                    GSToGC.NotifyHeroInfo msg = GSToGC.NotifyHeroInfo.parseFrom(payload);
                    heroInfos.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return true;
        });

        Hero hero1 = new Hero(h1, p1, 11001, "HeroA", "P1", GameObjectCamp.RED, 1000, 200);
        hero1.initialize();
        hero1.setVisible(true);
        hero1.setActive(true);
        hero1.setPosX(0);
        hero1.setPosZ(0);
        hero1.setLevel(7);
        hero1.setExperience(345);
        hero1.setFuryRunState(true);
        hero1.setAbsorbSlot(0, 501, 0);
        hero1.setAbsorbSlot(1, 502, 0);

        Hero hero2 = new Hero(h2, p2, 11002, "HeroB", "P2", GameObjectCamp.RED, 1000, 200);
        hero2.initialize();
        hero2.setVisible(true);
        hero2.setActive(true);
        hero2.setPosX(0);
        hero2.setPosZ(0);

        session.bindPlayerHeroObjGuid(p1, h1);
        session.registerUnit(hero1);

        long t0 = 1000;
        session.getSightSystem().tick(t0,
                session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
                session.getUnitRegistry().getUnitsMap());

        session.bindPlayerHeroObjGuid(p2, h2);
        session.registerUnit(hero2);
        appears.remove(p2);
        heroInfos.remove(p2);

        long t1 = 1200;
        session.getSightSystem().tick(t1,
                session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
                session.getUnitRegistry().getUnitsMap());

        HashSet<Long> appearedToP2 = new HashSet<>();
        List<GSToGC.GOAppear> appearMsgs = appears.get(p2);
        if (appearMsgs != null) {
            for (GSToGC.GOAppear m : appearMsgs) {
                for (GSToGC.GOAppear.AppearInfo info : m.getInfoList()) {
                    appearedToP2.add(info.getObjguid());
                }
            }
        }
        assertTrue(appearedToP2.contains(h1), "新 watcher 应先看到已存在 Hero 的 GOAppear");

        GSToGC.NotifyHeroInfo heroInfoSnapshot = null;
        List<GSToGC.NotifyHeroInfo> heroInfoMsgs = heroInfos.get(p2);
        if (heroInfoMsgs != null) {
            for (GSToGC.NotifyHeroInfo msg : heroInfoMsgs) {
                if (msg.getGuid() == h1) {
                    heroInfoSnapshot = msg;
                    break;
                }
            }
        }

        assertNotNull(heroInfoSnapshot, "新 watcher 看到已存在 Hero 时应收到其 NotifyHeroInfo 快照");
        assertEquals(7, heroInfoSnapshot.getLevel());
        assertEquals(345, heroInfoSnapshot.getExp());
        assertEquals(1, heroInfoSnapshot.getFury());
        assertEquals(501, heroInfoSnapshot.getAbsorb1());
        assertEquals(502, heroInfoSnapshot.getAbsorb2());

        session.unregisterUnit(h1, "end");
        session.unregisterUnit(h2, "end");
    }
}

