package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfig;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTriggerType;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectConfig;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("BattlePassiveTickSystem tick 编排拆分回归")
class BattlePassiveTickSystemTickTest {

    private final PassiveSkillConfigManager cfgMgr = PassiveSkillConfigManager.getInstance();

    @AfterEach
    void tearDown() {
        cfgMgr.clearAll();
    }

    @Test
    @DisplayName("tick 应按被动心跳再动作态补同步的顺序执行")
    void tickShouldRunPassiveAndSyncStagesInOrder() {
        RecordingBattlePassiveTickSystem system = new RecordingBattlePassiveTickSystem(false);

        system.tick(1000L, 50);

        assertEquals(List.of("passive", "sync"), system.getCalls());
    }

    @Test
    @DisplayName("tick 应隔离被动阶段异常并继续后续动作态补同步")
    void tickShouldIsolatePassiveStageFailureAndContinue() {
        RecordingBattlePassiveTickSystem system = new RecordingBattlePassiveTickSystem(true);

        assertDoesNotThrow(() -> system.tick(1000L, 50));
        assertEquals(List.of("passive", "sync"), system.getCalls());
    }

    @Test
    @DisplayName("被动回生结束后应当帧补发 FreeState")
    void tickShouldSyncFreeStateImmediatelyAfterReliveEnds() {
        cfgMgr.clearAll();

        BattleSession session = new BattleSession(9901L, "passive-phase-test");
        List<GSToGC.FreeState> freeStates = new ArrayList<>();
        session.setBattleOutbound((battleId, msg, otherMsgId) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState_VALUE) {
                freeStates.add((GSToGC.FreeState) msg);
            }
        });

        ActionStateSyncSystem actionStateSyncSystem = new ActionStateSyncSystem(session, session.getSightSystem());
        BattlePassiveTickSystem system = new BattlePassiveTickSystem(
                session,
                session.getPassiveSkillManager(),
                session.getUnitRegistry(),
                actionStateSyncSystem);

        TestGameUnit owner = new TestGameUnit(1001L, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10);
        owner.initialize();
        owner.setVisible(true);
        owner.setActive(true);
        owner.setPosX(0);
        owner.setPosZ(0);
        session.registerUnit(owner);

        TestGameUnit attacker = new TestGameUnit(2001L, GameObjectType.NPC, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        attacker.initialize();

        int passiveId = 9003;
        registerRelivePassive(passiveId);

        long nowMillis = 1000L;
        session.getPassiveSkillManager().addPassiveSkill(owner, passiveId, nowMillis);
        owner.takeFinalDamage(2000, attacker);
        assertTrue(owner.isDead());

        session.getPassiveSkillManager().trigger(owner, PassiveSkillTriggerType.DIE, attacker, 0, 0, 0, nowMillis);
        assertTrue(owner.isReliving());

        actionStateSyncSystem.syncIfNeeded(owner);
        freeStates.clear();

        system.tick(nowMillis + 200, 200);

        assertFalse(owner.isDead());
        assertFalse(owner.isReliving());
        assertTrue(freeStates.stream().anyMatch(msg -> msg.getObjguid() == owner.getObjectId()),
                "Expect FreeState synced in the same passive tick when relive ends");
    }

    private void registerRelivePassive(int passiveId) {
        PassiveEffectConfig effect = new PassiveEffectConfig();
        effect.setEffectId(1);
        effect.setType(PassiveEffectType.RELIVE);
        effect.setWaitMillis(200);
        effect.setHpBase(100);
        effect.setHpPercentPermille(500);
        effect.setMpBase(0);
        effect.setMpPercentPermille(500);

        PassiveSkillConfig cfg = new PassiveSkillConfig();
        cfg.setPassiveSkillId(passiveId);
        cfg.addTriggerType(PassiveSkillTriggerType.DIE);
        cfg.setTriggerRatePermille(1000);
        cfg.setEffectWhenDead(true);
        cfg.addPassiveEffect(effect);
        cfgMgr.register(cfg);
    }

    private static final class RecordingBattlePassiveTickSystem extends BattlePassiveTickSystem {
        private final List<String> calls = new ArrayList<>();
        private final boolean failPassiveStage;

        private RecordingBattlePassiveTickSystem(boolean failPassiveStage) {
            super(new BattleSession(8802L, "passive-tick-test"), null, null, null);
            this.failPassiveStage = failPassiveStage;
        }

        @Override
        protected void processPassiveSkillTick(long nowMillis, int deltaMillis) {
            calls.add("passive");
            if (failPassiveStage) {
                throw new IllegalStateException("passive stage failed");
            }
        }

        @Override
        protected void processPostPassiveActionStateSync() {
            calls.add("sync");
        }

        private List<String> getCalls() {
            return calls;
        }
    }

    private static class TestGameUnit extends GameUnit {
        protected TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
                               int maxHealth, int maxMana, double attack, double defense, double speed) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed);
        }

        @Override
        protected void checkDeadState() {
            // 测试实现
        }
    }
}
