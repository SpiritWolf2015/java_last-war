package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleWorldLifecycleService;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

@DisplayName("BattleUnitTickSystem tick 编排拆分回归")
class BattleUnitTickSystemTickTest {

    @Test
    @DisplayName("tick 应按单位流水线顺序执行并在 loop 后统一 auto-remove")
    void tickShouldRunUnitPipelineInOrderAndDrainAutoRemoveAfterLoop() {
        BattleSession session = new BattleSession(8803L, "unit-tick-order");
        TestGameUnit first = new TestGameUnit(101L, GameObjectType.HERO, GameObjectCamp.RED, 1000, 200, 10, 10, 10);
        TestGameUnit second = new TestGameUnit(102L, GameObjectType.HERO, GameObjectCamp.BLUE, 1000, 200, 10, 10, 10);
        session.registerUnit(first);
        session.registerUnit(second);

        RecordingBattleUnitTickSystem system = new RecordingBattleUnitTickSystem(session, 101L, false);

        system.tick(1000L, 50L);

        assertEquals(List.of(
                "101:heartbeat",
                "101:skill",
                "101:sync",
                "101:lifecycle",
                "102:heartbeat",
                "102:skill",
                "102:sync",
                "102:lifecycle",
                "remove:101"), system.getCalls());
    }

    @Test
    @DisplayName("tick 应隔离单个单位异常并继续后续单位")
    void tickShouldIsolateUnitFailureAndContinueNextUnit() {
        BattleSession session = new BattleSession(8804L, "unit-tick-failure");
        TestGameUnit first = new TestGameUnit(201L, GameObjectType.HERO, GameObjectCamp.RED, 1000, 200, 10, 10, 10);
        TestGameUnit second = new TestGameUnit(202L, GameObjectType.HERO, GameObjectCamp.BLUE, 1000, 200, 10, 10, 10);
        session.registerUnit(first);
        session.registerUnit(second);

        RecordingBattleUnitTickSystem system = new RecordingBattleUnitTickSystem(session, 0L, true);

        assertDoesNotThrow(() -> system.tick(1000L, 50L));
        assertEquals(List.of(
                "201:heartbeat",
                "201:skill",
                "202:heartbeat",
                "202:skill",
                "202:sync",
                "202:lifecycle"), system.getCalls());
    }

    @Test
    @DisplayName("tick 应按生命周期规则自动移除死亡超时召唤物")
    void tickShouldAutoRemoveDeadSummonByLifecycleRule() {
        BattleSession session = new BattleSession(8805L, "unit-tick-lifecycle");
        ActionStateSyncSystem actionStateSyncSystem = new ActionStateSyncSystem(session, session.getSightSystem());
        SkillStateSyncSystem skillStateSyncSystem = new SkillStateSyncSystem(session, session.getSightSystem());
        MovementSyncSystem movementSyncSystem = new MovementSyncSystem(session, session.getSightSystem());
        BattleWorldLifecycleService lifecycleService = new BattleWorldLifecycleService(
                session,
                session.getUnitRegistry(),
                session.getPlayerRegistry(),
                session.getPassiveSkillManager(),
                null,
                session.getSightSystem(),
                movementSyncSystem,
                actionStateSyncSystem,
                skillStateSyncSystem);
        BattleUnitTickSystem system = new BattleUnitTickSystem(
                session,
                session.getUnitRegistry(),
                lifecycleService,
                skillStateSyncSystem,
                actionStateSyncSystem,
                movementSyncSystem);

        NPC summon = new NPC(303L, 21023, "summon", GameObjectCamp.RED, 1000, 0, 30, 10, 4) {
            @Override
            protected void processAI(long currentTime, long deltaTime) {
            }
        };
        summon.setMasterGuid(9001L);
        session.registerUnit(summon);
        assertNotNull(session.getUnit(summon.getObjectId()));

        summon.die();
        long nowMillis = 3000L;
        summon.setDeathTime(nowMillis - 801);

        system.tick(nowMillis, 50L);

        assertNull(session.getUnit(summon.getObjectId()));
    }

    private static final class RecordingBattleUnitTickSystem extends BattleUnitTickSystem {
        private final List<String> calls = new ArrayList<>();
        private final long autoRemoveObjGuid;
        private final boolean failFirstUnitSkill;

        private RecordingBattleUnitTickSystem(BattleSession session, long autoRemoveObjGuid, boolean failFirstUnitSkill) {
            super(session, session.getUnitRegistry(), null, null, null, null);
            this.autoRemoveObjGuid = autoRemoveObjGuid;
            this.failFirstUnitSkill = failFirstUnitSkill;
        }

        @Override
        protected void processUnitHeartbeat(GameUnit unit, long nowMillis, long deltaMillis) {
            calls.add(unit.getObjectId() + ":heartbeat");
        }

        @Override
        protected void processUnitSkill(GameUnit unit, long nowMillis, long deltaMillis) {
            calls.add(unit.getObjectId() + ":skill");
            if (failFirstUnitSkill && unit.getObjectId() == 201L) {
                throw new IllegalStateException("unit skill phase failed");
            }
        }

        @Override
        protected void processUnitStateAndMovementSync(GameUnit unit, long nowMillis) {
            calls.add(unit.getObjectId() + ":sync");
        }

        @Override
        protected void processUnitLifecycle(GameUnit unit, long nowMillis, List<Long> autoRemoveObjGuids) {
            calls.add(unit.getObjectId() + ":lifecycle");
            if (unit.getObjectId() == autoRemoveObjGuid) {
                autoRemoveObjGuids.add(unit.getObjectId());
            }
        }

        @Override
        protected void unregisterAutoRemovedUnit(long objGuid) {
            calls.add("remove:" + objGuid);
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
