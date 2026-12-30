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
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

@DisplayName("视野 AOI：按对象类别的 owner-sight/强制可见策略")
class SightCategoryPolicyTest {

    static class TestGameUnit extends GameUnit {
        public TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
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
    @DisplayName("TRAP：仅 owner 可见（且对 owner 恒可见），对非 owner 即使在范围内也不可见")
    void trapShouldBeVisibleOnlyToOwner() {
        BattleSession session = BattleSessions.create(41L, "sight-trap-policy");

        long pOwner = 101L;
        long hOwner = 1001L;

        long pOther = 102L;
        long hOther = 1002L;

        session.getCapabilityBundle().bindPlayerHeroObjGuid(pOwner, hOwner);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(pOther, hOther);

        TestGameUnit heroOwner =
            new TestGameUnit(hOwner, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(heroOwner).initialize(heroOwner);
        heroOwner.setVisible(true);
        heroOwner.setActive(true);
        heroOwner.setPosX(0);
        heroOwner.setPosZ(0);

        TestGameUnit heroOther =
            new TestGameUnit(hOther, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(heroOther).initialize(heroOther);
        heroOther.setVisible(true);
        heroOther.setActive(true);
        heroOther.setPosX(0);
        heroOther.setPosZ(0);

        session.getCapabilityBundle().registerUnit(heroOwner);
        session.getCapabilityBundle().registerUnit(heroOther);

        Set<Long> received = new HashSet<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE) {
                received.add(guid);
            }
            return true;
        });

        // trap 放到非常远：按距离任何人都不该看到；但 owner-sight 要求 owner 仍可见。
        Position far = new Position(10_000, 0, 0);
        long trapObjGuid =
            session.getCapabilityBundle().getSightSystem().registerOrUpdateTrapModel(hOwner, /*trapId=*/30001,
                /*uniqueId=*/5001, far);
        assertTrue(trapObjGuid > 0);

        long t0 = 1000;
        session.getCapabilityBundle().getSightSystem().tick(t0,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        // 先验证：owner 可见 -> 能收到 aoi 定向发送
        session.getCapabilityBundle().getSightSystem().aoiSendToVisibleWatchers(trapObjGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE,
            dummyLeadingMsg(trapObjGuid));

        assertTrue(received.contains(pOwner), "owner watcher 应能收到 trap 相关定向消息");
        assertFalse(received.contains(pOther), "非 owner watcher 不应收到 trap 相关定向消息");

        // 再验证：把非 owner 拉到 trap 附近，仍不可见
        received.clear();
        heroOther.setPosX(10_000);
        heroOther.setPosZ(0);

        long t1 = 1600;
        session.getCapabilityBundle().getSightSystem().tick(t1,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        session.getCapabilityBundle().getSightSystem().aoiSendToVisibleWatchers(trapObjGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE,
            dummyLeadingMsg(trapObjGuid));

        assertTrue(received.contains(pOwner));
        assertFalse(received.contains(pOther));

        session.getCapabilityBundle().getSightSystem().unregisterTrapModel(hOwner, 5001);
        session.getCapabilityBundle().unregisterUnit(hOwner, "end");
        session.getCapabilityBundle().unregisterUnit(hOther, "end");
    }

    @Test
    @DisplayName("PRIVATE_EFFECT：仅 owner 可见（且对 owner 恒可见）")
    void privateEffectShouldBeVisibleOnlyToOwner() {
        BattleSession session = BattleSessions.create(42L, "sight-private-effect-policy");

        long pOwner = 201L;
        long hOwner = 2001L;

        long pOther = 202L;
        long hOther = 2002L;

        session.getCapabilityBundle().bindPlayerHeroObjGuid(pOwner, hOwner);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(pOther, hOther);

        TestGameUnit heroOwner =
            new TestGameUnit(hOwner, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(heroOwner).initialize(heroOwner);
        heroOwner.setVisible(true);
        heroOwner.setActive(true);
        heroOwner.setPosX(0);
        heroOwner.setPosZ(0);

        TestGameUnit heroOther =
            new TestGameUnit(hOther, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(heroOther).initialize(heroOther);
        heroOther.setVisible(true);
        heroOther.setActive(true);
        heroOther.setPosX(0);
        heroOther.setPosZ(0);

        session.getCapabilityBundle().registerUnit(heroOwner);
        session.getCapabilityBundle().registerUnit(heroOther);

        Set<Long> received = new HashSet<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE) {
                received.add(guid);
            }
            return true;
        });

        // private effect 放在敌方附近：敌方在距离内但仍不可见；owner 即使远也可见。
        Position nearOther = new Position(0, 0, 0);
        long objGuid = session.getCapabilityBundle().getSightSystem().registerOrUpdatePrivateEffectModel(hOwner,
            /*effectId=*/31001,
            /*uniqueId=*/6001, nearOther);
        assertTrue(objGuid > 0);

        long t0 = 1000;
        session.getCapabilityBundle().getSightSystem().tick(t0,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        session.getCapabilityBundle().getSightSystem().aoiSendToVisibleWatchers(objGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE,
            dummyLeadingMsg(objGuid));

        assertTrue(received.contains(pOwner));
        assertFalse(received.contains(pOther));

        session.getCapabilityBundle().getSightSystem().unregisterPrivateEffectModel(hOwner, 6001);
        session.getCapabilityBundle().unregisterUnit(hOwner, "end");
        session.getCapabilityBundle().unregisterUnit(hOther, "end");
    }

    @Test
    @DisplayName("LEVEL_OBJECT：对所有 watcher 恒可见")
    void levelObjectShouldBeVisibleToAllWatchers() {
        BattleSession session = BattleSessions.create(43L, "sight-level-object-policy");

        long p1 = 301L;
        long h1 = 3001L;

        long p2 = 302L;
        long h2 = 3002L;

        session.getCapabilityBundle().bindPlayerHeroObjGuid(p1, h1);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(p2, h2);

        TestGameUnit hero1 = new TestGameUnit(h1, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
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

        session.getCapabilityBundle().registerUnit(hero1);
        session.getCapabilityBundle().registerUnit(hero2);

        Set<Long> received = new HashSet<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE) {
                received.add(guid);
            }
            return true;
        });

        Position far = new Position(10_000, 0, 0);
        long objGuid =
            session.getCapabilityBundle().getSightSystem().registerOrUpdateLevelObjectModel(/*objectId=*/40001,
                /*uniqueId=*/7001, far);
        assertTrue(objGuid > 0);

        long t0 = 1000;
        session.getCapabilityBundle().getSightSystem().tick(t0,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        session.getCapabilityBundle().getSightSystem().aoiSendToVisibleWatchers(objGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE,
            dummyLeadingMsg(objGuid));

        assertTrue(received.contains(p1));
        assertTrue(received.contains(p2));

        session.getCapabilityBundle().getSightSystem().unregisterLevelObjectModel(7001);
        session.getCapabilityBundle().unregisterUnit(h1, "end");
        session.getCapabilityBundle().unregisterUnit(h2, "end");
    }
}
