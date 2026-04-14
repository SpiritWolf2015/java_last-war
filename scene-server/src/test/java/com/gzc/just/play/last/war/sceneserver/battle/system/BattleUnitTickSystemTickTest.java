package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleWorldLifecycleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.HeroAutoAttackRuntime;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;

import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;


import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;


import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;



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
    @DisplayName("tick 应在 Fury 运行态超时后发送 FuryState 与实时 SkillInfo 并退出怒气态")
    void tickShouldNotifyFuryStateAndSkillInfoWhenFuryRunTimesOut() throws Exception {
        BattleSession session = new BattleSession(8806L, "unit-tick-fury-timeout");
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

        long playerGuid = 901L;
        long heroGuid = 902L;
        int heroTypeId = 13011;
        ConcurrentHashMap<Long, List<GSToGC.FuryState>> furyStates = new ConcurrentHashMap<>();
        ConcurrentHashMap<Long, List<GSToGC.FuryVal>> furyVals = new ConcurrentHashMap<>();
        ConcurrentHashMap<Long, List<GSToGC.NotifySkillInfo>> skillInfos = new ConcurrentHashMap<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            try {
                if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyFuryState_VALUE) {
                    furyStates.computeIfAbsent(guid, k -> new ArrayList<>()).add(GSToGC.FuryState.parseFrom(payload));
                } else if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyFuryValue_VALUE) {
                    furyVals.computeIfAbsent(guid, k -> new ArrayList<>()).add(GSToGC.FuryVal.parseFrom(payload));
                } else if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillInfo_VALUE) {
                    skillInfos.computeIfAbsent(guid, k -> new ArrayList<>()).add(GSToGC.NotifySkillInfo.parseFrom(payload));
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return true;
        });

        UnitConfigManager.UnitConfig heroCfg = new UnitConfigManager.UnitConfig();
        heroCfg.heroSkillList = new int[]{93001, 93002, 93011, 93012, 93003, 0, 0};
        UnitConfigManager.getInstance().registerHeroConfig(heroTypeId, heroCfg);
        registerSkillConfig(93001, 5000);
        registerSkillConfig(93002, 5000);
        registerSkillConfig(93011, 5000);
        registerSkillConfig(93012, 5000);
        registerSkillConfig(93003, 5000);

        Hero hero = new Hero(heroGuid, playerGuid, heroTypeId, "HeroTimeout", "P3", GameObjectCamp.RED, 1000, 100);
        hero.initialize();
        hero.setVisible(true);
        hero.setActive(true);
        hero.setPosX(0);
        hero.setPosZ(0);
        hero.setCurrentFuryValue(100);
        hero.tryEnterFuryRunState(1L);

        session.bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.registerUnit(hero);
        Skill skill = session.getSkillManager(heroGuid).ensureSkill(93001);
        assertNotNull(skill);
        skill.cast(1L);
        session.getSightSystem().tick(1L,
                session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
                session.getUnitRegistry().getUnitsMap());
        furyStates.clear();
        furyVals.clear();
        skillInfos.clear();

        system.tick(Hero.FURY_RUN_DURATION_MS + 2L, 50L);

        assertFalse(hero.isFuryRunState());
        assertEquals(Hero.FURY_STATE_NULL, hero.getFuryState());
        List<GSToGC.FuryState> stateMsgs = furyStates.get(playerGuid);
        assertNotNull(stateMsgs);
        assertEquals(1, stateMsgs.size());
        assertEquals(Hero.FURY_STATE_NULL, stateMsgs.get(0).getState());
        assertEquals(heroGuid, stateMsgs.get(0).getGuid());
        assertNull(furyVals.get(playerGuid), "超时退出只应补发 FuryState，不应重复补发 FuryValue");

        List<GSToGC.NotifySkillInfo> skillInfoMsgs = skillInfos.get(playerGuid);
        assertNotNull(skillInfoMsgs, "Fury 超时退出后应补发实时 SkillInfo");
        assertEquals(5, skillInfoMsgs.size());
        GSToGC.NotifySkillInfo slot0Msg = skillInfoMsgs.stream()
                .filter(msg -> msg.getSkillslot() == 0)
                .findFirst()
                .orElse(null);
        GSToGC.NotifySkillInfo slot1Msg = skillInfoMsgs.stream()
                .filter(msg -> msg.getSkillslot() == 1)
                .findFirst()
                .orElse(null);
        assertNotNull(slot0Msg);
        assertNotNull(slot1Msg);
        assertEquals(93001, slot0Msg.getSkillid(), "退出 Fury 后 1 号槽应回到普通技能 ID");
        assertEquals(0, slot0Msg.getTime(), "退出 Fury 后重置的技能冷却应回到 0");
        assertEquals(93002, slot1Msg.getSkillid(), "退出 Fury 后 2 号槽应回到普通技能 ID");
    }


    @Test
    @DisplayName("tick 应驱动自动普攻从 Pursue 进入 UseSkill")
    void tickShouldDriveAutoAttackFromPursueToUseSkill() {
        BattleSession session = new BattleSession(8807L, "unit-tick-auto-attack");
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

        long playerGuid = 981L;
        long heroGuid = 982L;
        long enemyGuid = 983L;
        Hero hero = new Hero(heroGuid, playerGuid, 13021, "AutoHero", "P981", GameObjectCamp.RED, 1000, 200);
        hero.initialize();
        hero.setVisible(true);
        hero.setActive(true);
        hero.setPosX(0);
        hero.setPosZ(0);
        Hero enemy = new Hero(enemyGuid, 984L, 13022, "EnemyHero", "P984", GameObjectCamp.BLUE, 1000, 0);
        enemy.initialize();
        enemy.setVisible(true);
        enemy.setActive(true);
        enemy.setPosX(220);
        enemy.setPosZ(0);

        session.bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.registerUnit(hero);
        session.registerUnit(enemy);
        session.setLockedTarget(playerGuid, enemyGuid);
        session.setAutoAttack(playerGuid, enemyGuid, 1000L);

        system.tick(1000L, 50L);

        HeroAutoAttackRuntime runtime = session.getAutoAttack(playerGuid);
        assertNotNull(runtime);
        assertEquals(HeroAutoAttackRuntime.AttackState.PURSUE, runtime.getAttackState());
        assertTrue(hero.isMoving(), "超距时自动普攻应驱动 Hero 进入追击移动");

        enemy.setPosX(40);
        system.tick(1600L, 50L);

        Skill normalAttack = session.getSkillManager(heroGuid).getSkill(1001);
        assertNotNull(normalAttack, "自动普攻 heartbeat 应确保普通攻击技能已加载");
        assertTrue(normalAttack.getLastCastTime() > 0L, "进入普攻距离后应自动起手普通攻击技能");
        assertEquals(HeroAutoAttackRuntime.AttackState.USE_SKILL, runtime.getAttackState());
        assertFalse(hero.isMoving(), "进入普攻距离后应停止追击移动并切到 UseSkill 态");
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

    private static void registerSkillConfig(int skillId, int cooldownMs) {
        SkillConfig cfg = new SkillConfig();
        cfg.setSkillId(skillId);
        cfg.setSkillName("test-skill-" + skillId);
        cfg.setCooldownTime(cooldownMs);
        cfg.setReleaseWay(SkillConfig.ReleaseWay.NO_TARGET);
        cfg.setSkillTargetCate(SkillConfig.SkillTargetCate.SELF);
        SkillConfigManager.getInstance().addSkillConfig(cfg);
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
