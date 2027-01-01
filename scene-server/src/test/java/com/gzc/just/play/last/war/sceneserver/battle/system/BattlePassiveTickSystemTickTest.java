package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveConfigServices;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfig;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTriggerType;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectConfig;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectType;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;

@DisplayName("BattlePassiveTickSystem tick 编排拆分回归")
class BattlePassiveTickSystemTickTest {

    // 注：被动配置现在是进程级单例（Spring bean），单测里随 session 走；不再有全局静态实例可 clearAll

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
        BattleSession session = BattleSessions.create(9901L, "passive-phase-test");
        List<GSToGC.FreeState> freeStates = new ArrayList<>();
        session.setBattleOutbound((battleId, msg, otherMsgId) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState_VALUE) {
                freeStates.add((GSToGC.FreeState) msg);
            }
        });

        ActionStateSyncSystem actionStateSyncSystem = new ActionStateSyncSystem(
                        session.getCapabilityBundle(), session.getCapabilityBundle().getSightSystem(),
                QuerySupport.unitQuery(), new GameObjectService(new ProcessGameObjectQueryDao(),
                    new GameObjectWriteDao(), BattleValueFactoryServices.DAO),
                        new BattleMathService(BattleValueFactoryServices.DAO));
        BattlePassiveTickSystem system = new BattlePassiveTickSystem(
            session.getCapabilityBundle(),
            session.getPassiveSkillManager(),
            session.getUnitRegistry(),
            actionStateSyncSystem);

        // 对齐 C++：被动回生只对 NPC 生效，这里用 NPC 类型的 owner 验证回生结束后的 FreeState 同步
        TestNpc owner = new TestNpc(1001L, session);
        QuerySupport.unitQuery().getCombatAccess(owner).initialize(owner);
        owner.setVisible(true);
        owner.setActive(true);
        owner.setPosX(0);
        owner.setPosZ(0);
        session.getCapabilityBundle().registerUnit(owner);

        TestGameUnit attacker =
            new TestGameUnit(2001L, GameObjectType.NPC, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(attacker).initialize(attacker);

        int passiveId = 9003;
        registerRelivePassive(session, passiveId);

        long nowMillis = 1000L;
        session.getPassiveSkillManager().addPassiveSkill(owner, passiveId, nowMillis);
        QuerySupport.unitQuery().getCombatAccess(owner).takeFinalDamage(owner, 2000, attacker);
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

    private void registerRelivePassive(BattleSession session, int passiveId) {
        PassiveEffectConfig effect = new PassiveEffectConfig();
        effect.setEffectId(1);
        effect.setType(PassiveEffectType.RELIVE);
        PassiveConfigServices.EFFECT.setWaitMillis(effect, 200);
        PassiveConfigServices.EFFECT.setHpBase(effect, 100);
        PassiveConfigServices.EFFECT.setHpPercentPermille(effect, 500);
        PassiveConfigServices.EFFECT.setMpBase(effect, 0);
        PassiveConfigServices.EFFECT.setMpPercentPermille(effect, 500);

        PassiveSkillConfig cfg = new PassiveSkillConfig();
        cfg.setPassiveSkillId(passiveId);
        PassiveConfigServices.SKILL.addTriggerType(cfg, PassiveSkillTriggerType.DIE);
        PassiveConfigServices.SKILL.setTriggerRatePermille(cfg, 1000);
        cfg.setEffectWhenDead(true);
        PassiveConfigServices.SKILL.addPassiveEffect(cfg, effect);
        session.getCapabilityBundle().getPassiveSkillConfig().register(cfg);
    }

    private static final class RecordingBattlePassiveTickSystem extends BattlePassiveTickSystem {
        private final List<String> calls = new ArrayList<>();

        private final boolean failPassiveStage;

        private RecordingBattlePassiveTickSystem(boolean failPassiveStage) {
            super(BattleSessions.create(8802L, "passive-tick-test").getCapabilityBundle(), null,
                null, null);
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

    /** 测试用 NPC：被动回生只对 NPC 生效，需要一个真正的 NPC 子类实例。 */
    private static final class TestNpc extends com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC {

        private TestNpc(long objectId, BattleSession session) {
            super(objectId, 21001, "test-npc", GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10,
                session.getCapabilityBundle());
        }
    }

    private static class TestGameUnit extends GameUnit {
        protected TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
            int maxHealth, int maxMana, double attack, double defense, double speed) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed);
        }

    }
}
