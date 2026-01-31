package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("视野 AOI：HPChange 仅发给可见 watcher")
class SightHpChangeSyncTest {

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
    @DisplayName("HPChange：目标在视野内时应收到；离开视野后不应收到")
    void shouldSendHpChangeOnlyToVisibleWatchers() throws Exception {
        BattleSession session = new BattleSession(1L, "test");

        long playerGuid = 101L;
        long heroGuid = 1001L;
        long targetGuid = 2001L;

        ConcurrentHashMap<Long, List<GSToGC.HPChange>> received = new ConcurrentHashMap<>();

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


        // watcher hero
        TestGameUnit hero = new TestGameUnit(heroGuid, GameObjectType.HERO, GameObjectCamp.RED, 1000, 200, 10, 10, 10);
        hero.initialize();
        hero.setVisible(true);
        hero.setActive(true);
        hero.setPosX(0);
        hero.setPosZ(0);

        // target hero
        TestGameUnit target = new TestGameUnit(targetGuid, GameObjectType.HERO, GameObjectCamp.BLUE, 1000, 200, 10, 10, 10);
        target.initialize();
        target.setVisible(true);
        target.setActive(true);
        target.setPosX(10);
        target.setPosZ(0);

        session.bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.registerUnit(hero);
        session.registerUnit(target);

        // 跑一次视野 tick：建立可见性
        long t0 = 1000;
        session.getSightSystem().tick(t0,
                session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
                session.getUnitRegistry().getUnitsMap());

        received.clear();

        // 造成一次伤害：应只发给当前能看见 target 的 watcher
        target.takeFinalDamageWithPassive(100, hero, false, 100, t0);

        List<GSToGC.HPChange> msgs = received.get(playerGuid);
        assertNotNull(msgs);
        assertTrue(msgs.stream().anyMatch(m -> m.getGuid() == targetGuid && m.getHp() == target.getCurrentHealth()));

        // 移出视野
        received.clear();
        hero.setPosX(10000);
        hero.setPosZ(0);

        long t1 = 1600;
        session.getSightSystem().tick(t1,
                session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
                session.getUnitRegistry().getUnitsMap());

        // 再造成一次伤害：不应发送给该 player
        target.takeFinalDamageWithPassive(10, hero, false, 10, t1);

        List<GSToGC.HPChange> msgs2 = received.get(playerGuid);
        assertTrue(msgs2 == null || msgs2.isEmpty(), "Expect no HPChange when target is not visible");
    }

    @Test
    @DisplayName("OB：无英雄 watcher 也应收到全图对象的 HPChange")
    void obWatcherShouldReceiveHpChangeWithoutHero() throws Exception {
        BattleSession session = new BattleSession(2L, "ob");

        long obPlayerGuid = 901L;

        long attackerGuid = 3001L;
        long targetGuid = 3002L;

        ConcurrentHashMap<Long, List<GSToGC.HPChange>> received = new ConcurrentHashMap<>();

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
        TestGameUnit attacker = new TestGameUnit(attackerGuid, GameObjectType.HERO, GameObjectCamp.RED, 1000, 200, 10, 10, 10);
        attacker.initialize();
        attacker.setVisible(true);
        attacker.setActive(true);
        attacker.setPosX(0);
        attacker.setPosZ(0);

        TestGameUnit target = new TestGameUnit(targetGuid, GameObjectType.HERO, GameObjectCamp.BLUE, 1000, 200, 10, 10, 10);
        target.initialize();
        target.setVisible(true);
        target.setActive(true);
        target.setPosX(10000);
        target.setPosZ(0);

        session.registerUnit(attacker);
        session.registerUnit(target);

        // OB watcher：不绑定 hero（heroObjGuid=0），但标记为 observer
        session.setPlayerObserver(obPlayerGuid, true);
        session.bindPlayerHeroObjGuid(obPlayerGuid, 0L);

        // 跑一次视野 tick：建立 OB 可见关系（无 hero 也应生效）
        long t0 = 1000;
        session.getSightSystem().tick(t0,
                session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
                session.getUnitRegistry().getUnitsMap());

        received.clear();

        // 造成一次伤害：OB watcher 应收到
        target.takeFinalDamageWithPassive(10, attacker, false, 10, t0);

        List<GSToGC.HPChange> msgs = received.get(obPlayerGuid);
        assertNotNull(msgs);
        assertTrue(msgs.stream().anyMatch(m -> m.getGuid() == targetGuid && m.getHp() == target.getCurrentHealth()));
    }
}

