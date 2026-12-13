package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.TestBundles;
import com.gzc.just.play.last.war.sceneserver.battle.world.TestCapabilitySource;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.HeroConsts;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

@DisplayName("视野 AOI：新 watcher 快照补发")
class SightNewWatcherSnapshotTest {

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

    static class TestNpc extends NPC {
        public TestNpc(long objectId, int npcTypeId, GameObjectCamp camp) {
            super(objectId, npcTypeId, "test-npc", camp, 1000, 0, 10, 10, 10);
        }

        public TestNpc(long objectId, int npcTypeId, GameObjectCamp camp, BattleSession session) {
            super(objectId, npcTypeId, "test-npc", camp, 1000, 0, 10, 10, 10,
                TestBundles.from(new TestCapabilitySource(session)));
        }
    }

    @Test
    @DisplayName("非 fullUpdate tick：新 watcher 也应立即做一次全量检查并收到非敏感对象 Appear")
    void newWatcherShouldSeeNonSensitiveObjectsEvenWhenNotFullUpdate() throws Exception {
        BattleSession session = BattleSessions.create(11L, "new-watcher-snapshot");

        long p1 = 101L;
        long h1 = 1001L;

        long p2 = 102L;
        long h2 = 1002L;

        long npcGuid = 2001L;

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

        TestGameUnit hero1 =
            new TestGameUnit(h1, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10, session);
        new GameUnitQueryService().getCombatAccess(hero1).initialize(hero1);
        hero1.setVisible(true);
        hero1.setActive(true);
        hero1.setPosX(0);
        hero1.setPosZ(0);

        TestGameUnit hero2 =
            new TestGameUnit(h2, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10, session);
        new GameUnitQueryService().getCombatAccess(hero2).initialize(hero2);
        hero2.setVisible(true);
        hero2.setActive(true);
        hero2.setPosX(0);
        hero2.setPosZ(0);

        // 非敏感对象：静止 NPC（isSensitive=false）
        TestGameUnit npc =
            new TestGameUnit(npcGuid, GameObjectType.NPC, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10, session);
        new GameUnitQueryService().getCombatAccess(npc).initialize(npc);
        npc.setVisible(true);
        npc.setActive(true);
        npc.setPosX(10);
        npc.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(p1, h1);
        session.getCapabilityBundle().registerUnit(hero1);
        session.getCapabilityBundle().registerUnit(npc);

        // 第一次 tick：一定是 fullUpdate=true
        long t0 = 1000;
        session.getCapabilityBundle().getSightSystem().tick(t0,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        // 加入新 watcher（p2），并在 <500ms 内再 tick：fullUpdate=false
        session.getCapabilityBundle().bindPlayerHeroObjGuid(p2, h2);
        session.getCapabilityBundle().registerUnit(hero2);

        appears.remove(p2);

        long t1 = 1200;
        session.getCapabilityBundle().getSightSystem().tick(t1,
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

        session.getCapabilityBundle().unregisterUnit(h1, "end");
        session.getCapabilityBundle().unregisterUnit(h2, "end");
        session.getCapabilityBundle().unregisterUnit(npcGuid, "end");
    }

    @Test
    @DisplayName("新 watcher 进入视野时：Hero 应补发当前 NotifyHeroInfo 快照")
    void newWatcherShouldReceiveHeroInfoSnapshotForExistingHero() throws Exception {
        BattleSession session = BattleSessions.create(12L, "new-watcher-hero-info");

        long p1 = 201L;
        long h1 = 3001L;

        long p2 = 202L;
        long h2 = 3002L;

        Map<Long, List<GSToGC.GOAppear>> appears = new HashMap<>();
        Map<Long, List<GSToGC.NotifyHeroInfo>> heroInfos = new HashMap<>();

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

        Hero hero1 = new Hero(h1, p1, 11001, "HeroA", "P1", GameObjectCamp.CAMP_1, 1000, 200,
            TestBundles.from(new TestCapabilitySource(session)));
        new GameUnitQueryService().getCombatAccess(hero1).initialize(hero1);
        hero1.setVisible(true);
        hero1.setActive(true);
        hero1.setPosX(0);
        hero1.setPosZ(0);
        hero1.setLevel(7);
        hero1.setExperience(345);
        new HeroService().setFuryRunState(hero1, true);
        new HeroService().setAbsorbSlot(hero1, 0, 501, 0);
        new HeroService().setAbsorbSlot(hero1, 1, 502, 0);

        Hero hero2 = new Hero(h2, p2, 11002, "HeroB", "P2", GameObjectCamp.CAMP_1, 1000, 200,
            TestBundles.from(new TestCapabilitySource(session)));
        new GameUnitQueryService().getCombatAccess(hero2).initialize(hero2);
        hero2.setVisible(true);
        hero2.setActive(true);
        hero2.setPosX(0);
        hero2.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(p1, h1);
        session.getCapabilityBundle().registerUnit(hero1);

        long t0 = 1000;
        session.getCapabilityBundle().getSightSystem().tick(t0,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        session.getCapabilityBundle().bindPlayerHeroObjGuid(p2, h2);
        session.getCapabilityBundle().registerUnit(hero2);
        appears.remove(p2);
        heroInfos.remove(p2);

        long t1 = 1200;
        session.getCapabilityBundle().getSightSystem().tick(t1,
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
        assertEquals(HeroConsts.FURY_STATE_RUN, heroInfoSnapshot.getFury());
        assertEquals(501, heroInfoSnapshot.getAbsorb1());
        assertEquals(502, heroInfoSnapshot.getAbsorb2());

        session.getCapabilityBundle().unregisterUnit(h1, "end");
        session.getCapabilityBundle().unregisterUnit(h2, "end");
    }

    @Test
    @DisplayName("新 watcher 进入视野时：召唤物应补发当前 NotifySummonLifeTime 快照")
    void newWatcherShouldReceiveSummonLifeSnapshotForExistingSummon() throws Exception {
        BattleSession session = BattleSessions.create(13L, "new-watcher-summon-life");

        long p1 = 301L;
        long h1 = 4001L;
        long p2 = 302L;
        long h2 = 4002L;
        long summonGuid = 5001L;

        Map<Long, List<GSToGC.GOAppear>> appears = new HashMap<>();
        Map<Long, List<GSToGC.NotifySummonLifeTime>> lifeSnapshots = new HashMap<>();

        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            try {
                if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear_VALUE) {
                    GSToGC.GOAppear msg = GSToGC.GOAppear.parseFrom(payload);
                    appears.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                } else if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySummonLifeTime_VALUE) {
                    GSToGC.NotifySummonLifeTime msg = GSToGC.NotifySummonLifeTime.parseFrom(payload);
                    lifeSnapshots.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return true;
        });

        Hero hero1 = new Hero(h1, p1, 12001, "HeroA", "P1", GameObjectCamp.CAMP_1, 1000, 200,
            TestBundles.from(new TestCapabilitySource(session)));
        new GameUnitQueryService().getCombatAccess(hero1).initialize(hero1);
        hero1.setVisible(true);
        hero1.setActive(true);
        hero1.setPosX(0);
        hero1.setPosZ(0);

        Hero hero2 = new Hero(h2, p2, 12002, "HeroB", "P2", GameObjectCamp.CAMP_1, 1000, 200,
            TestBundles.from(new TestCapabilitySource(session)));
        new GameUnitQueryService().getCombatAccess(hero2).initialize(hero2);
        hero2.setVisible(true);
        hero2.setActive(true);
        hero2.setPosX(0);
        hero2.setPosZ(0);

        TestNpc summon = new TestNpc(summonGuid, 23001, GameObjectCamp.CAMP_2, session);
        new GameUnitQueryService().getCombatAccess(summon).initialize(summon);
        summon.setVisible(true);
        summon.setActive(true);
        summon.setMasterGuid(h1);
        summon.setPosX(12);
        summon.setPosZ(0);
        summon.setDirectionX(1);
        summon.setDirectionZ(0);
        new GameUnitWriteDao().setSummonTotalLife(summon, 5000, 1000);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(p1, h1);
        session.getCapabilityBundle().registerUnit(hero1);
        session.getCapabilityBundle().registerUnit(summon);

        long t0 = 1000;
        session.getCapabilityBundle().getSightSystem().tick(t0,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        session.getCapabilityBundle().bindPlayerHeroObjGuid(p2, h2);
        session.getCapabilityBundle().registerUnit(hero2);
        appears.remove(p2);
        lifeSnapshots.remove(p2);

        long t1 = 1200;
        session.getCapabilityBundle().getSightSystem().tick(t1,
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
        assertTrue(appearedToP2.contains(summonGuid), "新 watcher 应先看到已存在召唤物的 GOAppear");

        GSToGC.NotifySummonLifeTime lifeSnapshot = null;
        List<GSToGC.NotifySummonLifeTime> lifeMsgs = lifeSnapshots.get(p2);
        if (lifeMsgs != null) {
            for (GSToGC.NotifySummonLifeTime msg : lifeMsgs) {
                if (msg.getGuid() == summonGuid) {
                    lifeSnapshot = msg;
                    break;
                }
            }
        }

        assertNotNull(lifeSnapshot, "新 watcher 看到已存在召唤物时应收到其 NotifySummonLifeTime 快照");
        assertEquals(5000, lifeSnapshot.getLifetime());
        assertEquals(4800, lifeSnapshot.getResttime());
        assertEquals(12, lifeSnapshot.getPos().getX());
        assertEquals(0, lifeSnapshot.getPos().getZ());

        session.getCapabilityBundle().unregisterUnit(h1, "end");
        session.getCapabilityBundle().unregisterUnit(h2, "end");
        session.getCapabilityBundle().unregisterUnit(summonGuid, "end");
    }

    @Test
    @DisplayName("新 watcher 进入视野时：祭坛建筑应补发当前 NotifyAltarBSIco 快照")
    void newWatcherShouldReceiveAltarIconSnapshotForExistingBuilding() throws Exception {
        BattleSession session = BattleSessions.create(14L, "new-watcher-altar-icon");

        UnitConfig altarCfg = new UnitConfig();
        altarCfg.npcCate = 3;
        altarCfg.npcCateChild = 10;
        session.getCapabilityBundle().getUnitConfig().registerNpcConfig(21023, altarCfg);

        long p1 = 401L;
        long h1 = 6001L;
        long p2 = 402L;
        long h2 = 6002L;
        long altarGuid = 7001L;

        Map<Long, List<GSToGC.GOAppear>> appears = new HashMap<>();
        Map<Long, List<GSToGC.NotifyAltarBSIco>> altarIcons = new HashMap<>();

        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            try {
                if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear_VALUE) {
                    GSToGC.GOAppear msg = GSToGC.GOAppear.parseFrom(payload);
                    appears.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                } else if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyAltarBSIco_VALUE) {
                    GSToGC.NotifyAltarBSIco msg = GSToGC.NotifyAltarBSIco.parseFrom(payload);
                    altarIcons.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return true;
        });

        Hero hero1 = new Hero(h1, p1, 13001, "HeroA", "P1", GameObjectCamp.CAMP_1, 1000, 200,
            TestBundles.from(new TestCapabilitySource(session)));
        new GameUnitQueryService().getCombatAccess(hero1).initialize(hero1);
        hero1.setVisible(true);
        hero1.setActive(true);
        hero1.setPosX(0);
        hero1.setPosZ(0);

        Hero hero2 = new Hero(h2, p2, 13002, "HeroB", "P2", GameObjectCamp.CAMP_1, 1000, 200,
            TestBundles.from(new TestCapabilitySource(session)));
        new GameUnitQueryService().getCombatAccess(hero2).initialize(hero2);
        hero2.setVisible(true);
        hero2.setActive(true);
        hero2.setPosX(0);
        hero2.setPosZ(0);

        TestNpc altar = new TestNpc(altarGuid, 21023, GameObjectCamp.CAMP_2, session);

        new GameUnitQueryService().getCombatAccess(altar).initialize(altar);
        altar.setVisible(true);
        altar.setActive(true);
        altar.setPosX(15);
        altar.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(p1, h1);
        session.getCapabilityBundle().registerUnit(hero1);
        session.getCapabilityBundle().registerUnit(altar);

        long t0 = 1000;
        session.getCapabilityBundle().getSightSystem().tick(t0,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        session.getCapabilityBundle().updateAltarHeldNpcIcon(altarGuid, 22001, h1, true);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(p2, h2);
        session.getCapabilityBundle().registerUnit(hero2);
        appears.remove(p2);
        altarIcons.remove(p2);

        long t1 = 1200;
        session.getCapabilityBundle().getSightSystem().tick(t1,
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
        // 对齐 C++ CSSNPC::IfNotNeedSynSight（SSNPC.cpp:505-509）：建筑由客户端场景预置，
        // 服务端 SHALL NOT 下发 GOAppear，但 OnAppearInSight 的 CheckGUnitNPCICO 仍无条件执行。
        assertFalse(appearedToP2.contains(altarGuid), "新 watcher SHALL NOT 收到祭坛建筑的 GOAppear");

        GSToGC.NotifyAltarBSIco altarIconSnapshot = null;
        List<GSToGC.NotifyAltarBSIco> altarMsgs = altarIcons.get(p2);
        if (altarMsgs != null) {
            for (GSToGC.NotifyAltarBSIco msg : altarMsgs) {
                if (msg.getAltarid() == altarGuid) {
                    altarIconSnapshot = msg;
                    break;
                }
            }
        }

        assertNotNull(altarIconSnapshot, "新 watcher 看到已存在祭坛建筑时应收到其 NotifyAltarBSIco 快照");
        assertEquals(22001, altarIconSnapshot.getObjtype());
        assertEquals(BattleSession.ALTAR_ICON_OP_ADD, altarIconSnapshot.getOptype());

        session.getCapabilityBundle().unregisterUnit(h1, "end");
        session.getCapabilityBundle().unregisterUnit(h2, "end");
        session.getCapabilityBundle().unregisterUnit(altarGuid, "end");
    }
}
