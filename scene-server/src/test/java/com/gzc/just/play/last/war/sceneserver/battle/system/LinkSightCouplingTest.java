package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.effect.LinkEffect;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;

@DisplayName("Link 与 Sight 耦合：target 可见性变化触发 Start/Stop")
class LinkSightCouplingTest {

    static class TestGameUnit extends GameUnit {
        public TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
            int maxHealth, int maxMana, double attack, double defense, double speed) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed);
        }

        public TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
            int maxHealth, int maxMana, double attack, double defense, double speed,
            BattleSession session) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed,
                session.getCapabilityBundle());
        }

    }

    @Test
    @DisplayName("Link 作为 child-sight 对象：目标进入/离开 watcher 视野时应触发 StartLink/StopLink")
    void linkShouldAppearAndDisappearWithTargetVisibility() {
        BattleSession session = BattleSessions.create(63L, "link-sight-coupling");

        long p1 = 701L;
        long h1 = 7001L;

        long p2 = 702L;
        long h2 = 7002L;

        Set<Long> startReceivers = new HashSet<>();
        Set<Long> stopReceivers = new HashSet<>();

        session.setBattleUnicastOutbound((guid, msgId, payload) -> {
            if (msgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartLink_VALUE) {
                startReceivers.add(guid);
            } else if (msgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStopLink_VALUE) {
                stopReceivers.add(guid);
            }
            return true;
        });

        session.getCapabilityBundle().bindPlayerHeroObjGuid(p1, h1);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(p2, h2);

        TestGameUnit hero1 =
            new TestGameUnit(h1, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10, session);
        QuerySupport.unitQuery().getCombatAccess(hero1).initialize(hero1);
        hero1.setVisible(true);
        hero1.setActive(true);
        hero1.setPosX(0);
        hero1.setPosZ(0);

        TestGameUnit hero2 =
            new TestGameUnit(h2, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10, session);

        QuerySupport.unitQuery().getCombatAccess(hero2).initialize(hero2);
        hero2.setVisible(true);
        hero2.setActive(true);
        hero2.setPosX(5000);
        hero2.setPosZ(0);

        session.getCapabilityBundle().registerUnit(hero1);
        session.getCapabilityBundle().registerUnit(hero2);

        // 先跑一次 sight tick，建立“p1 看不到 h2”的基线。
        session.getCapabilityBundle().getSightSystem().tick(1000,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(95001);
        cfg.setEffectType(EffectType.LINK);
        cfg.setDuration(10_000);
        cfg.setRange(100_000);
        cfg.setLinkCanBeBreak(true);
        cfg.setLinkUseCasterPosAsStartPoint(true);

        LinkEffect link = new LinkEffect(cfg, hero1, Collections.singletonList(hero2), 1000,
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO));
        session.addEffect(link, 1000);
        session.getEffectManager().tick(1000, 100);

        assertFalse(startReceivers.contains(p1), "目标不可见时，不应给 watcher 下发 StartLink");

        // 让 p1 进入可见范围：应补发 StartLink（对齐 C++ Link.OnAppearInSight）。
        hero2.setPosX(10);
        hero2.setPosZ(0);
        session.getCapabilityBundle().getSightSystem().tick(1600,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        assertTrue(startReceivers.contains(p1), "目标进入视野后应给 watcher 下发 StartLink");

        // 再离开可见范围：应收到 StopLink（对齐 C++ Link.OnDisappearInSight）。
        hero2.setPosX(5000);
        hero2.setPosZ(0);
        session.getCapabilityBundle().getSightSystem().tick(2200,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        assertTrue(stopReceivers.contains(p1), "目标离开视野后应给 watcher 下发 StopLink");

        session.getCapabilityBundle().unregisterUnit(h1, "end");
        session.getCapabilityBundle().unregisterUnit(h2, "end");
    }

    @Test
    @DisplayName("Link 目标被 unregisterUnit 时：watcher 应收到 StopLink 并清理链路可见性")
    void unregisterTargetShouldStopVisibleLink() {
        BattleSession session = BattleSessions.create(64L, "link-sight-unregister");

        long p1 = 801L;
        long h1 = 8001L;
        long h2 = 8002L;

        Set<Long> startReceivers = new HashSet<>();
        Set<Long> stopReceivers = new HashSet<>();

        session.setBattleUnicastOutbound((guid, msgId, payload) -> {
            if (msgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartLink_VALUE) {
                startReceivers.add(guid);
            } else if (msgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStopLink_VALUE) {
                stopReceivers.add(guid);
            }
            return true;
        });

        session.getCapabilityBundle().bindPlayerHeroObjGuid(p1, h1);

        TestGameUnit hero1 =
            new TestGameUnit(h1, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10, session);
        QuerySupport.unitQuery().getCombatAccess(hero1).initialize(hero1);
        hero1.setVisible(true);
        hero1.setActive(true);
        hero1.setPosX(0);
        hero1.setPosZ(0);

        TestGameUnit hero2 =
            new TestGameUnit(h2, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10, session);
        QuerySupport.unitQuery().getCombatAccess(hero2).initialize(hero2);
        hero2.setVisible(true);
        hero2.setActive(true);
        hero2.setPosX(10);
        hero2.setPosZ(0);

        session.getCapabilityBundle().registerUnit(hero1);
        session.getCapabilityBundle().registerUnit(hero2);
        session.getCapabilityBundle().getSightSystem().tick(1000,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(95002);
        cfg.setEffectType(EffectType.LINK);
        cfg.setDuration(10_000);
        cfg.setRange(100_000);
        cfg.setLinkCanBeBreak(true);
        cfg.setLinkUseCasterPosAsStartPoint(true);

        LinkEffect link = new LinkEffect(cfg, hero1, Collections.singletonList(hero2), 1000,
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO));
        session.addEffect(link, 1000);
        session.getEffectManager().tick(1000, 100);

        assertTrue(startReceivers.contains(p1), "目标已在视野中时，应立即给 watcher 下发 StartLink");

        stopReceivers.clear();
        session.getCapabilityBundle().unregisterUnit(h2, "link-target-removed");
        assertTrue(stopReceivers.contains(p1), "目标被 unregisterUnit 后，应给 watcher 下发 StopLink");

        stopReceivers.clear();
        session.getCapabilityBundle().getSightSystem().tick(1600,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());
        assertFalse(stopReceivers.contains(p1), "链路已清理后，不应在后续 sight tick 重复 StopLink");

        session.getCapabilityBundle().unregisterUnit(h1, "end");
    }
}
