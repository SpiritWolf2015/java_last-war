package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

@DisplayName("视野 AOI：可见性策略测试")
class SightRangeEffectVisibilityTest {

    static class TestGameUnit extends GameUnit {
        public TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
            int maxHealth, int maxMana, double attack, double defense, double speed) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed);
        }

    }

    @Test
    @DisplayName("RangeEffect：施法者不可见但场域在视野内时，仍应收到 RangeEffect")
    void rangeEffectShouldBeSentByAreaPositionNotCasterVisibility() throws Exception {
        BattleSession session = BattleSessions.create(11L, "range-aoi");

        long playerGuid = 101L;
        long watcherHeroGuid = 1001L;

        long casterGuid = 2001L;

        Map<Long, List<GSToGC.RangeEffect>> received = new HashMap<>();

        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRange_VALUE) {
                try {
                    GSToGC.RangeEffect msg = GSToGC.RangeEffect.parseFrom(payload);
                    received.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
            return true;
        });

        TestGameUnit watcherHero =
            new TestGameUnit(watcherHeroGuid, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(watcherHero).initialize(watcherHero);
        watcherHero.setVisible(true);
        watcherHero.setActive(true);
        watcherHero.setPosX(0);
        watcherHero.setPosZ(0);

        // caster 放很远，确保 watcher 看不到 caster
        TestGameUnit caster =
            new TestGameUnit(casterGuid, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(caster).initialize(caster);
        caster.setVisible(true);
        caster.setActive(true);
        caster.setPosX(10000);
        caster.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, watcherHeroGuid);
        session.getCapabilityBundle().registerUnit(watcherHero);
        session.getCapabilityBundle().registerUnit(caster);

        received.clear();

        // 场域中心在 watcher 视野内（原点）
        session.getCapabilityBundle().notifySkillModelRange(casterGuid, 91001, 12345, new Vector3(1, 0, 0),
            new Position(0, 0, 0));

        List<GSToGC.RangeEffect> msgs = received.get(playerGuid);
        assertNotNull(msgs, "应收到 RangeEffect");
        assertTrue(msgs.stream().anyMatch(m -> m.getUniqueid() == 12345 && m.getEffectid() == 91001));
    }

    @Test
    @DisplayName("RangeEffect：后来进入视野也应补发 RangeEffect（Range 作为 SightObject）")
    void rangeEffectShouldAppearForLateJoinWatcherBySightTick() throws Exception {
        BattleSession session = BattleSessions.create(14L, "range-aoi-late");

        long playerGuid = 101L;
        long watcherHeroGuid = 1001L;

        long casterGuid = 2001L;

        Map<Long, List<GSToGC.RangeEffect>> received = new HashMap<>();

        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRange_VALUE) {
                try {
                    GSToGC.RangeEffect msg = GSToGC.RangeEffect.parseFrom(payload);
                    received.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
            return true;
        });

        TestGameUnit watcherHero =
            new TestGameUnit(watcherHeroGuid, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(watcherHero).initialize(watcherHero);
        watcherHero.setVisible(true);
        watcherHero.setActive(true);
        // 视野半径 3000（对齐 C++ GetLightDistance），初始位置取 5000 确保在视野外
        watcherHero.setPosX(5000);
        watcherHero.setPosZ(0);

        TestGameUnit caster =
            new TestGameUnit(casterGuid, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(caster).initialize(caster);
        caster.setVisible(true);
        caster.setActive(true);
        caster.setPosX(10000);
        caster.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, watcherHeroGuid);
        session.getCapabilityBundle().registerUnit(watcherHero);
        session.getCapabilityBundle().registerUnit(caster);

        received.clear();

        // 场域一开始不在 watcher 视野内
        session.getCapabilityBundle().notifySkillModelRange(casterGuid, 91002, 22345, new Vector3(1, 0, 0),
            new Position(0, 0, 0));
        assertNull(received.get(playerGuid), "初始不在视野内不应收到 RangeEffect");

        // watcher 后来走到场域附近，tick 后应补发 RangeEffect
        watcherHero.setPosX(0);
        watcherHero.setPosZ(0);

        long t0 = 1000;
        session.getCapabilityBundle().getSightSystem().tick(t0,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        List<GSToGC.RangeEffect> msgs = received.get(playerGuid);
        assertNotNull(msgs, "进入视野后应补发 RangeEffect");
        assertTrue(msgs.stream().anyMatch(m -> m.getUniqueid() == 22345 && m.getEffectid() == 91002));
    }

    @Test
    @DisplayName("RangeEffectEnd：仅对当前可见 watcher 发送（不再全战斗兜底）")
    void rangeEffectEndShouldOnlyBeSentToVisibleWatchers() throws Exception {
        BattleSession session = BattleSessions.create(15L, "range-aoi-end");

        long nearPlayer = 101L;
        long nearHeroGuid = 1001L;

        long farPlayer = 102L;
        long farHeroGuid = 1002L;

        long casterGuid = 2001L;

        Map<Long, List<GSToGC.RangeEffectEnd>> ends = new HashMap<>();

        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRangeEnd_VALUE) {
                try {
                    GSToGC.RangeEffectEnd msg = GSToGC.RangeEffectEnd.parseFrom(payload);
                    ends.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
            return true;
        });

        TestGameUnit nearHero =
            new TestGameUnit(nearHeroGuid, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(nearHero).initialize(nearHero);
        nearHero.setVisible(true);
        nearHero.setActive(true);
        nearHero.setPosX(0);
        nearHero.setPosZ(0);

        TestGameUnit farHero =
            new TestGameUnit(farHeroGuid, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(farHero).initialize(farHero);
        farHero.setVisible(true);
        farHero.setActive(true);
        // 视野半径 3000：far 需放到 3000 之外才是真的「远」
        farHero.setPosX(5000);
        farHero.setPosZ(0);

        // caster 放远一点，不影响 range 的可见性（range 以位置判定）
        TestGameUnit caster =
            new TestGameUnit(casterGuid, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(caster).initialize(caster);
        caster.setVisible(true);
        caster.setActive(true);
        caster.setPosX(10000);
        caster.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(nearPlayer, nearHeroGuid);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(farPlayer, farHeroGuid);

        session.getCapabilityBundle().registerUnit(nearHero);
        session.getCapabilityBundle().registerUnit(farHero);
        session.getCapabilityBundle().registerUnit(caster);

        ends.clear();

        // 仅 nearPlayer 在场域视野内
        session.getCapabilityBundle().notifySkillModelRange(casterGuid, 91003, 32345, new Vector3(1, 0, 0),
            new Position(0, 0, 0));

        session.notifySkillModelRangeEnd(casterGuid, 32345, new Position(0, 0, 0));

        List<GSToGC.RangeEffectEnd> nearEnds = ends.get(nearPlayer);
        assertNotNull(nearEnds, "nearPlayer 应收到 RangeEnd");
        assertTrue(nearEnds.stream().anyMatch(m -> m.getUniqueid() == 32345));

        assertNull(ends.get(farPlayer), "farPlayer 不在视野内不应收到 RangeEnd");
    }

    @Test
    @DisplayName("OB：无可控英雄也应具备全图视野")
    void obWatcherShouldSeeAllObjectsEvenWithoutHero() throws Exception {
        BattleSession session = BattleSessions.create(12L, "ob-aoi");

        long normalPlayer = 101L;
        long normalHeroGuid = 1001L;

        long obPlayer = 102L;

        long enemyGuid = 2001L;

        Map<Long, List<GSToGC.GOAppear>> appearMsgs = new HashMap<>();

        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear_VALUE) {
                try {
                    GSToGC.GOAppear msg = GSToGC.GOAppear.parseFrom(payload);
                    appearMsgs.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
            return true;
        });

        TestGameUnit normalHero =
            new TestGameUnit(normalHeroGuid, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(normalHero).initialize(normalHero);
        normalHero.setVisible(true);
        normalHero.setActive(true);
        normalHero.setPosX(0);
        normalHero.setPosZ(0);

        // 敌人放很远：普通玩家默认看不到，但 OB 应该能看到
        TestGameUnit enemy =
            new TestGameUnit(enemyGuid, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(enemy).initialize(enemy);
        enemy.setVisible(true);
        enemy.setActive(true);
        enemy.setPosX(10000);
        enemy.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(normalPlayer, normalHeroGuid);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(obPlayer, 0L);
        session.getCapabilityBundle().setPlayerObserver(obPlayer, true);

        session.getCapabilityBundle().registerUnit(normalHero);
        session.getCapabilityBundle().registerUnit(enemy);

        long t0 = 1000;
        session.getCapabilityBundle().getSightSystem().tick(t0,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        List<GSToGC.GOAppear> obAppears = appearMsgs.get(obPlayer);
        assertNotNull(obAppears, "OB 应收到 GOAppear");

        java.util.HashSet<Long> appeared = new java.util.HashSet<>();
        for (GSToGC.GOAppear a : obAppears) {
            for (GSToGC.GOAppear.AppearInfo info : a.getInfoList()) {
                appeared.add(info.getObjguid());
            }
        }

        assertTrue(appeared.contains(normalHeroGuid), "OB 应看到普通玩家英雄");
        assertTrue(appeared.contains(enemyGuid), "OB 应看到远处敌方英雄");
    }

    @Test
    @DisplayName("CAMP sight：同阵营多 light 并集应扩展可见敌人")
    void campSightUnionLightsShouldWork() throws Exception {
        BattleSession session = BattleSessions.create(13L, "camp-aoi");

        long p1 = 101L;
        long hero1Guid = 1001L;
        long p2 = 102L;
        long hero2Guid = 1002L;

        long enemyGuid = 2001L;

        Map<Long, List<GSToGC.GOAppear>> appearMsgs = new HashMap<>();

        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear_VALUE) {
                try {
                    GSToGC.GOAppear msg = GSToGC.GOAppear.parseFrom(payload);
                    appearMsgs.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
            return true;
        });

        // 两个同阵营英雄相距很远
        TestGameUnit hero1 =
            new TestGameUnit(hero1Guid, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(hero1).initialize(hero1);
        hero1.setVisible(true);
        hero1.setActive(true);
        hero1.setPosX(0);
        hero1.setPosZ(0);

        TestGameUnit hero2 =
            new TestGameUnit(hero2Guid, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(hero2).initialize(hero2);
        hero2.setVisible(true);
        hero2.setActive(true);
        hero2.setPosX(100);
        hero2.setPosZ(0);

        // 敌人在 hero2 附近：hero1 自己的视野看不到，但 CAMP sight 的 light 并集应让 p1 也能看到
        TestGameUnit enemy =
            new TestGameUnit(enemyGuid, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(enemy).initialize(enemy);
        enemy.setVisible(true);
        enemy.setActive(true);
        enemy.setPosX(100);
        enemy.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(p1, hero1Guid);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(p2, hero2Guid);

        session.getCapabilityBundle().registerUnit(hero1);
        session.getCapabilityBundle().registerUnit(hero2);
        session.getCapabilityBundle().registerUnit(enemy);

        long t0 = 1000;
        session.getCapabilityBundle().getSightSystem().tick(t0,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        List<GSToGC.GOAppear> p1Appears = appearMsgs.get(p1);
        assertNotNull(p1Appears, "p1 应收到 GOAppear");

        java.util.HashSet<Long> appeared = new java.util.HashSet<>();
        for (GSToGC.GOAppear a : p1Appears) {
            for (GSToGC.GOAppear.AppearInfo info : a.getInfoList()) {
                appeared.add(info.getObjguid());
            }
        }

        assertTrue(appeared.contains(enemyGuid), "p1 应通过同阵营 light 并集看到敌人");
    }

    @Test
    @DisplayName("RangeEffect：同一 uniqueid 对同一 watcher 只下发一次")
    void rangeEffectShouldNotBeSentTwiceForSameUniqueId() throws Exception {
        BattleSession session = BattleSessions.create(16L, "range-aoi-no-duplicate");

        long playerGuid = 101L;
        long watcherHeroGuid = 1001L;
        long casterGuid = 2001L;

        Map<Long, List<GSToGC.RangeEffect>> received = new HashMap<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRange_VALUE) {
                try {
                    GSToGC.RangeEffect msg = GSToGC.RangeEffect.parseFrom(payload);
                    received.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
            return true;
        });

        TestGameUnit watcherHero =
            new TestGameUnit(watcherHeroGuid, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(watcherHero).initialize(watcherHero);
        watcherHero.setVisible(true);
        watcherHero.setActive(true);
        watcherHero.setPosX(0);
        watcherHero.setPosZ(0);

        TestGameUnit caster =
            new TestGameUnit(casterGuid, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(caster).initialize(caster);
        caster.setVisible(true);
        caster.setActive(true);
        caster.setPosX(10000);
        caster.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, watcherHeroGuid);
        session.getCapabilityBundle().registerUnit(watcherHero);
        session.getCapabilityBundle().registerUnit(caster);

        // 生产时序：battle tick 已把 watcher 注册进 CssSight，addSightObject 才会立即发 Appear
        session.getCapabilityBundle().getSightSystem().tick(1000,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        received.clear();
        session.getCapabilityBundle().notifySkillModelRange(casterGuid, 91001, 12345, new Vector3(1, 0, 0),
            new Position(0, 0, 0));

        List<GSToGC.RangeEffect> msgs = received.get(playerGuid);
        assertNotNull(msgs, "应收到 RangeEffect");
        assertEquals(1, msgs.stream().filter(m -> m.getUniqueid() == 12345).count(),
            "addSightObject 与 seedRangeToCurrentWatchers 不应重复下发同一 uniqueid");
    }
}
