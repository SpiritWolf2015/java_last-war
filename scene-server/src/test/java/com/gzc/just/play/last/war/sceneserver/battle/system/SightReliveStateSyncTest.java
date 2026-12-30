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

@DisplayName("视野 Appear：Reliving 状态同步测试")
class SightReliveStateSyncTest {

    static class TestGameUnit extends GameUnit {
        public TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
            int maxHealth, int maxMana, double attack, double defense, double speed) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed);
        }

    }

    @Test
    @DisplayName("对象进入视野时，如果处于 Reliving，应补发 NotifyGameObjectReliveState")
    void shouldSendReliveStateSnapshotOnAppear() {
        BattleSession session = BattleSessions.create(1L, "test");

        long playerGuid = 101L;
        long heroGuid = 1001L;
        long targetGuid = 2001L;

        Map<Long, List<GSToGC.NotifyGameObjectReliveState>> received = new HashMap<>();

        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectReliveState_VALUE) {
                try {
                    GSToGC.NotifyGameObjectReliveState msg = GSToGC.NotifyGameObjectReliveState.parseFrom(payload);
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

        // 目标 NPC
        TestGameUnit target =
            new TestGameUnit(targetGuid, GameObjectType.NPC, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(target).initialize(target);
        target.setVisible(true);
        target.setActive(true);
        target.setPosX(10);
        target.setPosZ(0);

        // 模拟“死亡后进入回生中间态”
        QuerySupport.unitQuery().getCombatAccess(target).die(target);
        session.getCapabilityBundle().beginReliving(target, 5_000);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(target);

        long t0 = 1_000;
        session.getCapabilityBundle().getSightSystem().tick(t0,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        List<GSToGC.NotifyGameObjectReliveState> msgs = received.get(playerGuid);
        assertNotNull(msgs);
        assertTrue(msgs.stream().anyMatch(m -> m.getGuid() == targetGuid), "Expect relive state sent on appear");
    }
}
