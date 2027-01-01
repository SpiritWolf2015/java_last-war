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
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.SkillState;

@DisplayName("视野 Appear：技能态 SyncState 快照测试")
class SightSkillStateSyncTest {

    static class TestGameUnit extends GameUnit {
        public TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
            int maxHealth, int maxMana, double attack, double defense, double speed) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed);
        }

    }

    @Test
    @DisplayName("对象进入视野时，如果处于 PREPARING，应补发 PrepareSkillState")
    void shouldSendPrepareSkillStateSnapshotOnAppear() {
        BattleSession session = BattleSessions.create(1L, "test");

        long playerGuid = 101L;
        long heroGuid = 1001L;
        long casterGuid = 2001L;
        long tarGuid = 3001L;

        Map<Long, List<GSToGC.PrepareSkillState>> received = new HashMap<>();

        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectPrepareSkillState_VALUE) {
                try {
                    GSToGC.PrepareSkillState msg = GSToGC.PrepareSkillState.parseFrom(payload);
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

        // 施法单位
        TestGameUnit caster =
            new TestGameUnit(casterGuid, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(caster).initialize(caster);
        caster.setVisible(true);
        caster.setActive(true);
        caster.setPosX(10);
        caster.setPosZ(0);

        // 模拟技能准备态
        new GameUnitWriteDao(new SkillStateAccessImpl()).setSkillSyncState(caster,
            SkillState.PREPARING,
            /*skillId=*/123, /*targetGuid=*/tarGuid);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(caster);

        long t0 = 1_000;
        session.getCapabilityBundle().getSightSystem().tick(t0,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        List<GSToGC.PrepareSkillState> msgs = received.get(playerGuid);
        assertNotNull(msgs);
        assertTrue(
            msgs.stream()
                .anyMatch(m -> m.getObjguid() == casterGuid && m.getSkillid() == 123 && m.getTarguid() == tarGuid),
            "Expect PrepareSkillState sent on appear");
    }

    @Test
    @DisplayName("技能态快照：Prepare/Releasing/Using/Lasting 四种消息都能按 watcher 定向下发")
    void shouldSendAllSkillStateSnapshotsToWatcher() {
        BattleSession session = BattleSessions.create(1L, "test");

        long playerGuid = 101L;
        long casterGuid = 2001L;
        long tarGuid = 3001L;

        java.util.ArrayList<Integer> msgIds = new java.util.ArrayList<>();

        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (guid == playerGuid) {
                msgIds.add(otherMsgId);
            }
            return true;
        });

        TestGameUnit caster =
            new TestGameUnit(casterGuid, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(caster).initialize(caster);
        caster.setVisible(true);
        caster.setActive(true);
        caster.setPosX(10);
        caster.setPosZ(0);

        session.getCapabilityBundle().registerUnit(caster);

        new GameUnitWriteDao(new SkillStateAccessImpl()).setSkillSyncState(caster,
            SkillState.PREPARING, 123, tarGuid);
        session.getCapabilityBundle().sendStateSnapshotToWatcher(playerGuid, caster);

        new GameUnitWriteDao(new SkillStateAccessImpl()).setSkillSyncState(caster,
            SkillState.RELEASING, 123, tarGuid);
        session.getCapabilityBundle().sendStateSnapshotToWatcher(playerGuid, caster);

        new GameUnitWriteDao(new SkillStateAccessImpl()).setSkillSyncState(caster,
            SkillState.USING, 123, tarGuid);
        session.getCapabilityBundle().sendStateSnapshotToWatcher(playerGuid, caster);

        new GameUnitWriteDao(new SkillStateAccessImpl()).setSkillSyncState(caster,
            SkillState.LASTING, 123, tarGuid);
        session.getCapabilityBundle().sendStateSnapshotToWatcher(playerGuid, caster);

        assertTrue(msgIds.contains(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectPrepareSkillState_VALUE));
        assertTrue(msgIds.contains(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectReleaseSkillState_VALUE));
        assertTrue(msgIds.contains(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectUsingSkillState_VALUE));
        assertTrue(msgIds.contains(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectLastingSkillState_VALUE));
    }
}
