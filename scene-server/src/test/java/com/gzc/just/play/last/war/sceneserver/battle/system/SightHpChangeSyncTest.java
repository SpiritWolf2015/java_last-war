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
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

@DisplayName("视野 AOI：HPChange 仅发给可见 watcher")
class SightHpChangeSyncTest {

    static class TestGameUnit extends GameUnit {
        public TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
            int maxHealth, int maxMana, double attack, double defense, double speed) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed);
        }

    }

    @Test
    @DisplayName("HPChange：目标在视野内时应收到；离开视野后不应收到")
    void shouldSendHpChangeOnlyToVisibleWatchers() throws Exception {
        BattleSession session = BattleSessions.create(1L, "test");

        long playerGuid = 101L;
        long heroGuid = 1001L;
        long targetGuid = 2001L;

        Map<Long, List<GSToGC.HPChange>> received = new HashMap<>();

        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyHPChange_VALUE) {
                try {
                    GSToGC.HPChange msg = GSToGC.HPChange.parseFrom(payload);
                    received.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
            return true;
        });

        // 观察者英雄
        TestGameUnit hero =
            new TestGameUnit(heroGuid, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(hero).initialize(hero);
        hero.setVisible(true);
        hero.setActive(true);
        hero.setPosX(0);
        hero.setPosZ(0);

        // 目标英雄
        TestGameUnit target =
            new TestGameUnit(targetGuid, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(target).initialize(target);
        target.setVisible(true);
        target.setActive(true);
        target.setPosX(10);
        target.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(target);

        // 跑一次视野 tick：建立可见性
        long t0 = 1000;
        session.getCapabilityBundle().getSightSystem().tick(t0,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        received.clear();

        // 造成一次伤害：应只发给当前能看见 target 的 watcher
        QuerySupport.unitQuery().getCombatAccess(target).takeFinalDamageWithPassive(target, 100, hero, false, false,
            100, t0);

        List<GSToGC.HPChange> msgs = received.get(playerGuid);
        assertNotNull(msgs);
        assertTrue(msgs.stream().anyMatch(m -> m.getGuid() == targetGuid && m.getHp() == target.getCurrentHealth()));

        // 移出视野
        received.clear();
        hero.setPosX(10000);
        hero.setPosZ(0);

        long t1 = 1600;
        session.getCapabilityBundle().getSightSystem().tick(t1,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        // 再造成一次伤害：不应发送给该 player
        QuerySupport.unitQuery().getCombatAccess(target).takeFinalDamageWithPassive(target, 10, hero, false,
            false, 10, t1);

        List<GSToGC.HPChange> msgs2 = received.get(playerGuid);
        assertTrue(msgs2 == null || msgs2.isEmpty(), "Expect no HPChange when target is not visible");
    }

    @Test
    @DisplayName("多 Light 并集：同阵营 watcher 应共享视野（队友看到的敌人你也能收到同步）")
    void campSightShouldShareEnemyVisibilityAcrossAlliedWatchers() throws Exception {
        BattleSession session = BattleSessions.create(3L, "camp");

        long player1 = 101L;
        long hero1Guid = 1101L;

        long player2 = 102L;
        long hero2Guid = 1102L;

        long enemyGuid = 2201L;

        Map<Long, List<GSToGC.HPChange>> received = new HashMap<>();

        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyHPChange_VALUE) {
                try {
                    GSToGC.HPChange msg = GSToGC.HPChange.parseFrom(payload);
                    received.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
            return true;
        });

        TestGameUnit hero1 =
            new TestGameUnit(hero1Guid, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(hero1).initialize(hero1);
        hero1.setVisible(true);
        hero1.setActive(true);
        // 放很远：自己看不到 enemy
        hero1.setPosX(10000);
        hero1.setPosZ(0);

        TestGameUnit hero2 =
            new TestGameUnit(hero2Guid, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(hero2).initialize(hero2);
        hero2.setVisible(true);
        hero2.setActive(true);
        // 放在原点：能看到 enemy
        hero2.setPosX(0);
        hero2.setPosZ(0);

        TestGameUnit enemy =
            new TestGameUnit(enemyGuid, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(enemy).initialize(enemy);
        enemy.setVisible(true);
        enemy.setActive(true);
        enemy.setPosX(10);
        enemy.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(player1, hero1Guid);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(player2, hero2Guid);

        session.getCapabilityBundle().registerUnit(hero1);
        session.getCapabilityBundle().registerUnit(hero2);
        session.getCapabilityBundle().registerUnit(enemy);

        // tick 建立可见性：按阵营 sight 共享视野，player1 应也能“看见” enemy
        long t0 = 1000;
        session.getCapabilityBundle().getSightSystem().tick(t0,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        received.clear();

        QuerySupport.unitQuery().getCombatAccess(enemy).takeFinalDamageWithPassive(enemy, 10, hero2, false,
            false, 10, t0);

        List<GSToGC.HPChange> p1 = received.get(player1);
        List<GSToGC.HPChange> p2 = received.get(player2);

        assertNotNull(p2);
        assertTrue(p2.stream().anyMatch(m -> m.getGuid() == enemyGuid));

        assertNotNull(p1, "同阵营视野共享：即使自身远离也应收到敌方同步");
        assertTrue(p1.stream().anyMatch(m -> m.getGuid() == enemyGuid));
    }

    @Test
    @DisplayName("OB：无英雄 watcher 也应收到全图对象的 HPChange")
    void obWatcherShouldReceiveHpChangeWithoutHero() throws Exception {

        BattleSession session = BattleSessions.create(2L, "ob");

        long obPlayerGuid = 901L;

        long attackerGuid = 3001L;
        long targetGuid = 3002L;

        Map<Long, List<GSToGC.HPChange>> received = new HashMap<>();

        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyHPChange_VALUE) {
                try {
                    GSToGC.HPChange msg = GSToGC.HPChange.parseFrom(payload);
                    received.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
            return true;
        });

        // 注册一个攻击者与目标（位置很远也无所谓，OB 应全图可见）
        TestGameUnit attacker =
            new TestGameUnit(attackerGuid, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(attacker).initialize(attacker);
        attacker.setVisible(true);
        attacker.setActive(true);
        attacker.setPosX(0);
        attacker.setPosZ(0);

        TestGameUnit target =
            new TestGameUnit(targetGuid, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(target).initialize(target);
        target.setVisible(true);
        target.setActive(true);
        target.setPosX(10000);
        target.setPosZ(0);

        session.getCapabilityBundle().registerUnit(attacker);
        session.getCapabilityBundle().registerUnit(target);

        // OB watcher：不绑定 hero（heroObjGuid=0），但标记为 observer
        session.getCapabilityBundle().setPlayerObserver(obPlayerGuid, true);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(obPlayerGuid, 0L);

        // 跑一次视野 tick：建立 OB 可见关系（无 hero 也应生效）
        long t0 = 1000;
        session.getCapabilityBundle().getSightSystem().tick(t0,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        received.clear();

        // 造成一次伤害：OB watcher 应收到
        QuerySupport.unitQuery().getCombatAccess(target).takeFinalDamageWithPassive(target, 10, attacker, false,
            false, 10, t0);

        List<GSToGC.HPChange> msgs = received.get(obPlayerGuid);
        assertNotNull(msgs);
        assertTrue(msgs.stream().anyMatch(m -> m.getGuid() == targetGuid && m.getHp() == target.getCurrentHealth()));
    }
}
