package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.ai.AttackState;
import com.gzc.just.play.last.war.sceneserver.ai.HeroAiState;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePojoQueryDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleWorldLifecycleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.config.ReleaseWay;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillTargetCate;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.HeroConsts;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.process.HeroSkillChaseService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPositionQueryDao;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;

@DisplayName("BattleUnitTickSystem tick 编排拆分回归")
class BattleUnitTickSystemTickTest {

    @Test
    @DisplayName("tick 应按单位流水线顺序执行并在 loop 后统一 auto-remove")
    void tickShouldRunUnitPipelineInOrderAndDrainAutoRemoveAfterLoop() {
        BattleSession session = BattleSessions.create(8803L, "unit-tick-order");
        TestGameUnit first = new TestGameUnit(101L, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10);
        TestGameUnit second = new TestGameUnit(102L, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        session.getCapabilityBundle().registerUnit(first);
        session.getCapabilityBundle().registerUnit(second);

        RecordingBattleUnitTickSystem system = new RecordingBattleUnitTickSystem(session, 101L, false);

        system.tick(1000L, 50L);

        assertEquals(List.of(
            "101:heartbeat",
            "101:want-skill",
            "101:auto-attack",
            "101:stand-attack",
            "101:move-by-path",
            "101:skill",
            "101:sync",
            "101:lifecycle",
            "102:heartbeat",
            "102:want-skill",
            "102:auto-attack",
            "102:stand-attack",
            "102:move-by-path",
            "102:skill",
            "102:sync",
            "102:lifecycle",
            "remove:101"), system.getCalls());

    }

    @Test
    @DisplayName("tick 应隔离单个单位异常并继续后续单位")
    void tickShouldIsolateUnitFailureAndContinueNextUnit() {
        BattleSession session = BattleSessions.create(8804L, "unit-tick-failure");
        TestGameUnit first = new TestGameUnit(201L, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10);
        TestGameUnit second = new TestGameUnit(202L, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        session.getCapabilityBundle().registerUnit(first);
        session.getCapabilityBundle().registerUnit(second);

        RecordingBattleUnitTickSystem system = new RecordingBattleUnitTickSystem(session, 0L, true);

        assertDoesNotThrow(() -> system.tick(1000L, 50L));
        assertEquals(List.of(
            "201:heartbeat",
            "201:want-skill",
            "201:auto-attack",
            "201:stand-attack",
            "201:move-by-path",
            "201:skill",
            "202:heartbeat",
            "202:want-skill",
            "202:auto-attack",
            "202:stand-attack",
            "202:move-by-path",
            "202:skill",
            "202:sync",
            "202:lifecycle"), system.getCalls());

    }

    @Test
    @DisplayName("tick 应在 Fury 运行态超时后发送 FuryState 与实时 SkillInfo 并退出怒气态")
    void tickShouldNotifyFuryStateAndSkillInfoWhenFuryRunTimesOut() throws Exception {
        BattleSession session = BattleSessions.create(8806L, "unit-tick-fury-timeout");
        ActionStateSyncSystem actionStateSyncSystem = new ActionStateSyncSystem(
                        session.getCapabilityBundle(), session.getCapabilityBundle().getSightSystem(),
                QuerySupport.unitQuery(), new GameObjectService(new ProcessGameObjectQueryDao(),
                    new GameObjectWriteDao(), BattleValueFactoryServices.DAO),
                        new BattleMathService(BattleValueFactoryServices.DAO));
        SkillStateSyncSystem skillStateSyncSystem = new SkillStateSyncSystem(session.getCapabilityBundle(),
            session.getCapabilityBundle(),
                        session.getCapabilityBundle().getSightSystem(), QuerySupport.unitQuery(),
                new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                    BattleValueFactoryServices.DAO),
                    new BattleMathService(BattleValueFactoryServices.DAO), new SkillStateService());
        MovementSyncSystem movementSyncSystem = new MovementSyncSystem(session.getCapabilityBundle(),
                        session.getCapabilityBundle(), session.getCapabilityBundle().getSightSystem(),
                QuerySupport.unitQuery(), new GameObjectService(new ProcessGameObjectQueryDao(),
                    new GameObjectWriteDao(), BattleValueFactoryServices.DAO),
                        new BattleMathService(BattleValueFactoryServices.DAO));
        BattleWorldLifecycleService lifecycleService = new BattleWorldLifecycleService(
            session.getCapabilityBundle(),
            session.getCapabilityBundle(),
            session.getCapabilityBundle(),
            session.getCapabilityBundle(),
            session.getUnitRegistry(),
            session.getPlayerRegistry(),
            session.getPassiveSkillManager(),
            null,
            session.getCapabilityBundle().getSightSystem(),
            movementSyncSystem,
            actionStateSyncSystem,
            skillStateSyncSystem, QuerySupport.unitQuery(),
                new GameUnitWriteDao(new SkillStateAccessImpl()));
        BattleUnitTickSystem system = new BattleUnitTickSystem(
            session.getCapabilityBundle(), session.getCapabilityBundle(),
                session.getCapabilityBundle(),
                    session.getCapabilityBundle(),
                    session.getCapabilityBundle(),
                        session.getCapabilityBundle(),
            session.getUnitRegistry(),
            lifecycleService,
            skillStateSyncSystem,
            actionStateSyncSystem,
                        movementSyncSystem, QuerySupport.unitQuery(),
                            new GameUnitWriteDao(new SkillStateAccessImpl()),
                HeroServices.SERVICE, new HeroAiStateService(),
                    new CampRelationService(new ProcessGameObjectCampQueryDao()),
                new HeroAutoAttackService(new HeroSkillChaseService(new BattlePojoQueryDao(),
                    new ProcessGameUnitQueryDao(),
                        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                            BattleValueFactoryServices.DAO),
                            new ProcessPositionQueryDao()),
                    QuerySupport.unitQuery(),
                                new HeroAiStateService(),
                            new GameUnitQueryService(new SkillStateService(),
                                new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                                    BattleValueFactoryServices.DAO),
                                    new BattleMathService(BattleValueFactoryServices.DAO),
                                        BattleValueFactoryServices.DAO),
                                    new CampRelationService(new ProcessGameObjectCampQueryDao())),
                        new RobotPathRuntimeService(new ProcessGameObjectCampQueryDao()),
                new HeroSkillChaseService(new BattlePojoQueryDao(), new ProcessGameUnitQueryDao(),
                    new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                        BattleValueFactoryServices.DAO),
                        new ProcessPositionQueryDao()));

        long playerGuid = 901L;
        long heroGuid = 902L;
        int heroTypeId = 13011;
        Map<Long, List<GSToGC.FuryState>> furyStates = new HashMap<>();
        Map<Long, List<GSToGC.FuryVal>> furyVals = new HashMap<>();
        Map<Long, List<GSToGC.NotifySkillInfo>> skillInfos = new HashMap<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            try {
                if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyFuryState_VALUE) {
                    furyStates.computeIfAbsent(guid, k -> new ArrayList<>()).add(GSToGC.FuryState.parseFrom(payload));
                } else if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyFuryValue_VALUE) {
                    furyVals.computeIfAbsent(guid, k -> new ArrayList<>()).add(GSToGC.FuryVal.parseFrom(payload));
                } else if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillInfo_VALUE) {
                    skillInfos.computeIfAbsent(guid, k -> new ArrayList<>())
                        .add(GSToGC.NotifySkillInfo.parseFrom(payload));
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return true;
        });

        UnitConfig heroCfg = new UnitConfig();
        heroCfg.heroSkillList = new int[]{93001, 93002, 93011, 93012, 93003, 0, 0};
        session.getCapabilityBundle().getUnitConfig().registerHeroConfig(heroTypeId, heroCfg);
        registerSkillConfig(session, 93001, 5000);
        registerSkillConfig(session, 93002, 5000);
        registerSkillConfig(session, 93011, 5000);
        registerSkillConfig(session, 93012, 5000);
        registerSkillConfig(session, 93003, 5000);

        Hero hero = new Hero(heroGuid, playerGuid, heroTypeId, "HeroTimeout", "P3", GameObjectCamp.CAMP_1, 1000, 100);
        QuerySupport.unitQuery().getCombatAccess(hero).initialize(hero);
        hero.setVisible(true);
        hero.setActive(true);
        hero.setPosX(0);
        hero.setPosZ(0);
        HeroServices.SERVICE.setCurrentFuryValue(hero, 100);
        QuerySupport.unitQuery().getBehaviorAccess(hero).tryEnterFuryRunState(hero, 1L);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        Skill skill = session.getCapabilityBundle().getSkillManager(heroGuid).ensureSkill(93001);
        assertNotNull(skill);
        skill.cast(1L);
        session.getCapabilityBundle().getSightSystem().tick(1L,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());
        furyStates.clear();
        furyVals.clear();
        skillInfos.clear();

        system.tick(HeroConsts.FURY_RUN_DURATION_MS + 2L, 50L);

        assertFalse(HeroServices.SERVICE.isFuryRunState(hero));
        assertEquals(HeroConsts.FURY_STATE_NULL, HeroServices.SERVICE.getFuryState(hero));
        List<GSToGC.FuryState> stateMsgs = furyStates.get(playerGuid);
        assertNotNull(stateMsgs);
        assertEquals(1, stateMsgs.size());
        assertEquals(HeroConsts.FURY_STATE_NULL, stateMsgs.get(0).getState());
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
        BattleSession session = BattleSessions.create(8807L, "unit-tick-auto-attack");
        ActionStateSyncSystem actionStateSyncSystem = new ActionStateSyncSystem(
                        session.getCapabilityBundle(), session.getCapabilityBundle().getSightSystem(),
                QuerySupport.unitQuery(), new GameObjectService(new ProcessGameObjectQueryDao(),
                    new GameObjectWriteDao(), BattleValueFactoryServices.DAO),
                        new BattleMathService(BattleValueFactoryServices.DAO));
        SkillStateSyncSystem skillStateSyncSystem = new SkillStateSyncSystem(session.getCapabilityBundle(),
            session.getCapabilityBundle(),
                        session.getCapabilityBundle().getSightSystem(), QuerySupport.unitQuery(),
                new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                    BattleValueFactoryServices.DAO),
                    new BattleMathService(BattleValueFactoryServices.DAO), new SkillStateService());
        MovementSyncSystem movementSyncSystem = new MovementSyncSystem(session.getCapabilityBundle(),
                        session.getCapabilityBundle(), session.getCapabilityBundle().getSightSystem(),
                QuerySupport.unitQuery(), new GameObjectService(new ProcessGameObjectQueryDao(),
                    new GameObjectWriteDao(), BattleValueFactoryServices.DAO),
                        new BattleMathService(BattleValueFactoryServices.DAO));
        BattleWorldLifecycleService lifecycleService = new BattleWorldLifecycleService(
            session.getCapabilityBundle(),
            session.getCapabilityBundle(),
            session.getCapabilityBundle(),
            session.getCapabilityBundle(),
            session.getUnitRegistry(),
            session.getPlayerRegistry(),
            session.getPassiveSkillManager(),
            null,
            session.getCapabilityBundle().getSightSystem(),
            movementSyncSystem,
            actionStateSyncSystem,
            skillStateSyncSystem, QuerySupport.unitQuery(),
                new GameUnitWriteDao(new SkillStateAccessImpl()));
        BattleUnitTickSystem system = new BattleUnitTickSystem(
            session.getCapabilityBundle(), session.getCapabilityBundle(),
                session.getCapabilityBundle(),
                    session.getCapabilityBundle(),
                    session.getCapabilityBundle(),
                        session.getCapabilityBundle(),
            session.getUnitRegistry(),
            lifecycleService,
            skillStateSyncSystem,
            actionStateSyncSystem,
                        movementSyncSystem, QuerySupport.unitQuery(),
                            new GameUnitWriteDao(new SkillStateAccessImpl()),
                HeroServices.SERVICE, new HeroAiStateService(),
                    new CampRelationService(new ProcessGameObjectCampQueryDao()),
                new HeroAutoAttackService(new HeroSkillChaseService(new BattlePojoQueryDao(),
                    new ProcessGameUnitQueryDao(),
                        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                            BattleValueFactoryServices.DAO),
                            new ProcessPositionQueryDao()),
                    QuerySupport.unitQuery(),
                                new HeroAiStateService(),
                            new GameUnitQueryService(new SkillStateService(),
                                new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                                    BattleValueFactoryServices.DAO),
                                    new BattleMathService(BattleValueFactoryServices.DAO),
                                        BattleValueFactoryServices.DAO),
                                    new CampRelationService(new ProcessGameObjectCampQueryDao())),
                        new RobotPathRuntimeService(new ProcessGameObjectCampQueryDao()),
                new HeroSkillChaseService(new BattlePojoQueryDao(), new ProcessGameUnitQueryDao(),
                    new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                        BattleValueFactoryServices.DAO),
                        new ProcessPositionQueryDao()));

        long playerGuid = 981L;
        long heroGuid = 982L;
        long enemyGuid = 983L;
        Hero hero = new Hero(heroGuid, playerGuid, 13021, "AutoHero", "P981", GameObjectCamp.CAMP_1, 1000, 200);
        QuerySupport.unitQuery().getCombatAccess(hero).initialize(hero);
        hero.setVisible(true);
        hero.setActive(true);
        hero.setPosX(0);
        hero.setPosZ(0);
        Hero enemy = new Hero(enemyGuid, 984L, 13022, "EnemyHero", "P984", GameObjectCamp.CAMP_2, 1000, 0);
        QuerySupport.unitQuery().getCombatAccess(enemy).initialize(enemy);
        enemy.setVisible(true);
        enemy.setActive(true);
        enemy.setPosX(220);
        enemy.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(enemy);
        session.getCapabilityBundle().setLockedTarget(playerGuid, enemyGuid);
        session.getCapabilityBundle().setAutoAttack(playerGuid, enemyGuid, 1000L);

        system.tick(1000L, 50L);

        HeroAiState heroAi = session.heroAiQueryService().getHeroAi(playerGuid);
        assertNotNull(heroAi);
        assertEquals(AttackState.PURSUE, heroAi.getAttackState());
        assertTrue(QuerySupport.unitQuery().isMoving(hero), "超距时自动普攻应驱动 Hero 进入追击移动");

        enemy.setPosX(40);
        system.tick(1600L, 50L);

        Skill normalAttack = session.getCapabilityBundle().getSkillManager(heroGuid).getSkill(1001);
        assertNotNull(normalAttack, "自动普攻 heartbeat 应确保普通攻击技能已加载");
        assertTrue(normalAttack.getLastCastTime() > 0L, "进入普攻距离后应自动起手普通攻击技能");
        assertEquals(AttackState.USE_SKILL, heroAi.getAttackState());
        assertFalse(QuerySupport.unitQuery().isMoving(hero), "进入普攻距离后应停止追击移动并切到 UseSkill 态");
    }

    @Test
    @DisplayName("非 AI Hero 静止且有锁敌时：tick 应走站立普攻兜底")
    void tickShouldFallbackToStandNormalAttackForNonAiHero() {
        BattleSession session = BattleSessions.create(8808L, "unit-tick-stand-attack");
        long playerGuid = 991L;
        long heroGuid = 992L;
        long enemyGuid = 993L;
        session.addPlayer(playerGuid, "P991");
        registerNormalAttackConfig(session, 120f, 1000);

        Hero hero = new Hero(heroGuid, playerGuid, 13031, "StandHero", "P991", GameObjectCamp.CAMP_1, 1000, 200);
        QuerySupport.unitQuery().getCombatAccess(hero).initialize(hero);
        hero.setVisible(true);
        hero.setActive(true);
        hero.setPosX(0);
        hero.setPosZ(0);

        Hero enemy = new Hero(enemyGuid, 994L, 13032, "StandEnemy", "P994", GameObjectCamp.CAMP_2, 1000, 0);
        QuerySupport.unitQuery().getCombatAccess(enemy).initialize(enemy);
        enemy.setVisible(true);
        enemy.setActive(true);
        enemy.setPosX(40);
        enemy.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(enemy);
        session.getCapabilityBundle().setLockedTarget(playerGuid, enemyGuid);

        BattleUnitTickSystem system = createUnitTickSystem(session);
        system.tick(1000L, 50L);

        Skill normalAttack = session.getCapabilityBundle().getSkillManager(heroGuid).getSkill(1001);
        assertNotNull(normalAttack, "站立普攻兜底应确保普通攻击技能已加载");
        assertTrue(normalAttack.getLastCastTime() > 0L, "非 AI Hero 静止且目标在射程内时应直接起手普通攻击");
        assertTrue(session.heroAiQueryService().isStandAttacking(playerGuid), "起手后应建立 stand-attack 运行态");
        assertFalse(session.isAutoAttacking(playerGuid), "站立普攻兜底不应误建 auto-attack runtime");
        assertFalse(QuerySupport.unitQuery().isMoving(hero), "站立普攻兜底不应驱动 Hero 进入追击移动");
    }

    @Test
    @DisplayName("AI Hero 静止且有锁敌时：tick 不应走站立普攻兜底")
    void tickShouldSkipStandNormalAttackForAiHero() {
        BattleSession session = BattleSessions.create(8809L, "unit-tick-stand-attack-ai");
        long playerGuid = 995L;
        long heroGuid = 996L;
        long enemyGuid = 997L;
        session.addPlayer(playerGuid, "P995");
        session.getCapabilityBundle().setPlayerIsAi(playerGuid, true);
        registerNormalAttackConfig(session, 120f, 1000);

        Hero hero = new Hero(heroGuid, playerGuid, 13033, "AiStandHero", "P995", GameObjectCamp.CAMP_1, 1000, 200);
        QuerySupport.unitQuery().getCombatAccess(hero).initialize(hero);
        hero.setVisible(true);
        hero.setActive(true);
        hero.setPosX(0);
        hero.setPosZ(0);

        Hero enemy = new Hero(enemyGuid, 998L, 13034, "AiStandEnemy", "P998", GameObjectCamp.CAMP_2, 1000, 0);
        QuerySupport.unitQuery().getCombatAccess(enemy).initialize(enemy);
        enemy.setVisible(true);
        enemy.setActive(true);
        enemy.setPosX(40);
        enemy.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(enemy);
        session.getCapabilityBundle().setLockedTarget(playerGuid, enemyGuid);

        BattleUnitTickSystem system = createUnitTickSystem(session);
        system.tick(1000L, 50L);

        Skill normalAttack = session.getCapabilityBundle().getSkillManager(heroGuid).getSkill(1001);
        assertTrue(normalAttack == null || normalAttack.getLastCastTime() == 0L,
            "AI Hero 仍应由机器人 BT/auto-attack 主链驱动，不走 stand fallback");
        assertFalse(session.heroAiQueryService().isStandAttacking(playerGuid), "AI Hero 不应残留 stand-attack runtime");

    }

    @Test
    @DisplayName("stand-attack 尾窗到点后：tick 应清理站立普攻运行态")
    void tickShouldClearStandAttackOnCooldownTail() {
        BattleSession session = BattleSessions.create(8810L, "unit-tick-stand-tail");
        long playerGuid = 999L;
        long heroGuid = 1000L;
        session.addPlayer(playerGuid, "P999");
        registerNormalAttackConfig(session, 120f, 1000);

        Hero hero = new Hero(heroGuid, playerGuid, 13035, "TailHero", "P999", GameObjectCamp.CAMP_1, 1000, 200);
        QuerySupport.unitQuery().getCombatAccess(hero).initialize(hero);
        hero.setVisible(true);
        hero.setActive(true);
        hero.setPosX(0);
        hero.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().setStandAttack(playerGuid, 1000L);
        Skill normalAttack = session.getCapabilityBundle().getSkillManager(heroGuid).ensureSkill(1001);
        normalAttack.updateCooldown(1000L);

        BattleUnitTickSystem system = createUnitTickSystem(session);
        system.tick(1901L, 50L);

        assertFalse(session.heroAiQueryService().isStandAttacking(playerGuid), "冷却尾窗进入 100ms 内后应清理 stand-attack 运行态");
    }

    @Test
    @DisplayName("tick 应按生命周期规则自动移除死亡超时召唤物")
    void tickShouldAutoRemoveDeadSummonByLifecycleRule() {

        BattleSession session = BattleSessions.create(8805L, "unit-tick-lifecycle");
        ActionStateSyncSystem actionStateSyncSystem = new ActionStateSyncSystem(
                        session.getCapabilityBundle(), session.getCapabilityBundle().getSightSystem(),
                QuerySupport.unitQuery(), new GameObjectService(new ProcessGameObjectQueryDao(),
                    new GameObjectWriteDao(), BattleValueFactoryServices.DAO),
                        new BattleMathService(BattleValueFactoryServices.DAO));
        SkillStateSyncSystem skillStateSyncSystem = new SkillStateSyncSystem(session.getCapabilityBundle(),
            session.getCapabilityBundle(),
                        session.getCapabilityBundle().getSightSystem(), QuerySupport.unitQuery(),
                new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                    BattleValueFactoryServices.DAO),
                    new BattleMathService(BattleValueFactoryServices.DAO), new SkillStateService());
        MovementSyncSystem movementSyncSystem = new MovementSyncSystem(session.getCapabilityBundle(),
                        session.getCapabilityBundle(), session.getCapabilityBundle().getSightSystem(),
                QuerySupport.unitQuery(), new GameObjectService(new ProcessGameObjectQueryDao(),
                    new GameObjectWriteDao(), BattleValueFactoryServices.DAO),
                        new BattleMathService(BattleValueFactoryServices.DAO));
        BattleWorldLifecycleService lifecycleService = new BattleWorldLifecycleService(
            session.getCapabilityBundle(),
            session.getCapabilityBundle(),
            session.getCapabilityBundle(),
            session.getCapabilityBundle(),
            session.getUnitRegistry(),
            session.getPlayerRegistry(),
            session.getPassiveSkillManager(),
            null,
            session.getCapabilityBundle().getSightSystem(),
            movementSyncSystem,
            actionStateSyncSystem,
            skillStateSyncSystem, QuerySupport.unitQuery(),
                new GameUnitWriteDao(new SkillStateAccessImpl()));
        BattleUnitTickSystem system = new BattleUnitTickSystem(
            session.getCapabilityBundle(), session.getCapabilityBundle(),
                session.getCapabilityBundle(),
                    session.getCapabilityBundle(),
                    session.getCapabilityBundle(),
                        session.getCapabilityBundle(),
            session.getUnitRegistry(),
            lifecycleService,
            skillStateSyncSystem,
            actionStateSyncSystem,
                        movementSyncSystem, QuerySupport.unitQuery(),
                            new GameUnitWriteDao(new SkillStateAccessImpl()),
                HeroServices.SERVICE, new HeroAiStateService(),
                    new CampRelationService(new ProcessGameObjectCampQueryDao()),
                new HeroAutoAttackService(new HeroSkillChaseService(new BattlePojoQueryDao(),
                    new ProcessGameUnitQueryDao(),
                        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                            BattleValueFactoryServices.DAO),
                            new ProcessPositionQueryDao()),
                    QuerySupport.unitQuery(),
                                new HeroAiStateService(),
                            new GameUnitQueryService(new SkillStateService(),
                                new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                                    BattleValueFactoryServices.DAO),
                                    new BattleMathService(BattleValueFactoryServices.DAO),
                                        BattleValueFactoryServices.DAO),
                                    new CampRelationService(new ProcessGameObjectCampQueryDao())),
                        new RobotPathRuntimeService(new ProcessGameObjectCampQueryDao()),
                new HeroSkillChaseService(new BattlePojoQueryDao(), new ProcessGameUnitQueryDao(),
                    new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                        BattleValueFactoryServices.DAO),
                        new ProcessPositionQueryDao()));

        NPC summon = new NPC(303L, 21023, "summon", GameObjectCamp.CAMP_1, 1000, 0, 30, 10, 4) {
            // 匿名内部类
        };
        summon.setMasterGuid(9001L);
        session.getCapabilityBundle().registerUnit(summon);
        assertNotNull(session.getCapabilityBundle().getUnit(summon.getObjectId()));

        QuerySupport.unitQuery().getCombatAccess(summon).die(summon);
        long nowMillis = 3000L;
        summon.setDeathTime(nowMillis - 801);

        system.tick(nowMillis, 50L);

        assertNull(session.getCapabilityBundle().getUnit(summon.getObjectId()));
    }

    private static BattleUnitTickSystem createUnitTickSystem(BattleSession session) {
        ActionStateSyncSystem actionStateSyncSystem = new ActionStateSyncSystem(
                        session.getCapabilityBundle(), session.getCapabilityBundle().getSightSystem(),
                QuerySupport.unitQuery(), new GameObjectService(new ProcessGameObjectQueryDao(),
                    new GameObjectWriteDao(), BattleValueFactoryServices.DAO),
                        new BattleMathService(BattleValueFactoryServices.DAO));
        SkillStateSyncSystem skillStateSyncSystem = new SkillStateSyncSystem(session.getCapabilityBundle(),
            session.getCapabilityBundle(),
                        session.getCapabilityBundle().getSightSystem(), QuerySupport.unitQuery(),
                new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                    BattleValueFactoryServices.DAO),
                    new BattleMathService(BattleValueFactoryServices.DAO), new SkillStateService());
        MovementSyncSystem movementSyncSystem = new MovementSyncSystem(session.getCapabilityBundle(),
                        session.getCapabilityBundle(), session.getCapabilityBundle().getSightSystem(),
                QuerySupport.unitQuery(), new GameObjectService(new ProcessGameObjectQueryDao(),
                    new GameObjectWriteDao(), BattleValueFactoryServices.DAO),
                        new BattleMathService(BattleValueFactoryServices.DAO));
        BattleWorldLifecycleService lifecycleService = new BattleWorldLifecycleService(
            session.getCapabilityBundle(),
            session.getCapabilityBundle(),
            session.getCapabilityBundle(),
            session.getCapabilityBundle(),
            session.getUnitRegistry(),
            session.getPlayerRegistry(),
            session.getPassiveSkillManager(),
            null,
            session.getCapabilityBundle().getSightSystem(),
            movementSyncSystem,
            actionStateSyncSystem,
            skillStateSyncSystem, QuerySupport.unitQuery(),
                new GameUnitWriteDao(new SkillStateAccessImpl()));
        return new BattleUnitTickSystem(
            session.getCapabilityBundle(), session.getCapabilityBundle(),
                session.getCapabilityBundle(),
                    session.getCapabilityBundle(),
                    session.getCapabilityBundle(),
                        session.getCapabilityBundle(),
            session.getUnitRegistry(),
            lifecycleService,
            skillStateSyncSystem,
            actionStateSyncSystem,
                        movementSyncSystem, QuerySupport.unitQuery(),
                            new GameUnitWriteDao(new SkillStateAccessImpl()),
                HeroServices.SERVICE, new HeroAiStateService(),
                    new CampRelationService(new ProcessGameObjectCampQueryDao()),
                new HeroAutoAttackService(new HeroSkillChaseService(new BattlePojoQueryDao(),
                    new ProcessGameUnitQueryDao(),
                        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                            BattleValueFactoryServices.DAO),
                            new ProcessPositionQueryDao()),
                    QuerySupport.unitQuery(),
                                new HeroAiStateService(),
                            new GameUnitQueryService(new SkillStateService(),
                                new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                                    BattleValueFactoryServices.DAO),
                                    new BattleMathService(BattleValueFactoryServices.DAO),
                                        BattleValueFactoryServices.DAO),
                                    new CampRelationService(new ProcessGameObjectCampQueryDao())),
                        new RobotPathRuntimeService(new ProcessGameObjectCampQueryDao()),
                new HeroSkillChaseService(new BattlePojoQueryDao(), new ProcessGameUnitQueryDao(),
                    new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                        BattleValueFactoryServices.DAO),
                        new ProcessPositionQueryDao()));
    }

    private static void registerSkillConfig(BattleSession session, int skillId, int cooldownMs) {
        SkillConfig cfg = new SkillConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService(), new SkillTypeService());
        cfg.setSkillId(skillId);
        cfg.setSkillName("test-skill-" + skillId);
        cfg.setCooldownTime(cooldownMs);
        cfg.setReleaseWay(ReleaseWay.NO_TARGET);
        cfg.setSkillTargetCate(SkillTargetCate.SELF);
        session.getCapabilityBundle().getSkillConfig().addSkillConfig(cfg);
    }

    private static void registerNormalAttackConfig(BattleSession session, float castRange, int cooldownMs) {
        SkillConfig cfg = new SkillConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService(), new SkillTypeService());
        cfg.setSkillId(1001);
        cfg.setSkillName("test-normal-attack");
        cfg.setSkillType(com.gzc.just.play.last.war.sceneserver.skill.SkillType.NORMAL_ATTACK);

        cfg.setCooldownTime(cooldownMs);
        cfg.setCastRange(castRange);
        cfg.setManaCost(0);
        cfg.setCanTargetEnemy(true);
        cfg.setCanTargetAlly(false);
        cfg.setCanTargetSelf(false);
        cfg.setRequiresTarget(true);
        cfg.setReleaseWay(ReleaseWay.NEED_TARGET);
        cfg.setSkillTargetCate(SkillTargetCate.ENEMY);
        session.getCapabilityBundle().getSkillConfig().addSkillConfig(cfg);
    }

    private static final class RecordingBattleUnitTickSystem extends BattleUnitTickSystem {

        private final List<String> calls = new ArrayList<>();

        private final long autoRemoveObjGuid;

        private final boolean failFirstUnitSkill;

        private RecordingBattleUnitTickSystem(BattleSession session, long autoRemoveObjGuid,
            boolean failFirstUnitSkill) {
            super(session.getCapabilityBundle(),
                session.getCapabilityBundle(),
                session.getCapabilityBundle(),
                    session.getCapabilityBundle(),
                    session.getCapabilityBundle(),
                        session.getCapabilityBundle(),
                                session.getUnitRegistry(), null, null, null, null, QuerySupport.unitQuery(),
                    new GameUnitWriteDao(new SkillStateAccessImpl()), HeroServices.SERVICE,
                        new HeroAiStateService(),
                    new CampRelationService(new ProcessGameObjectCampQueryDao()),
                    new HeroAutoAttackService(new HeroSkillChaseService(new BattlePojoQueryDao(),
                        new ProcessGameUnitQueryDao(),
                            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                                BattleValueFactoryServices.DAO),
                                new ProcessPositionQueryDao()),
                        QuerySupport.unitQuery(),
                        new HeroAiStateService(), new GameUnitQueryService(new SkillStateService(),
                            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                                BattleValueFactoryServices.DAO),
                                new BattleMathService(BattleValueFactoryServices.DAO), BattleValueFactoryServices.DAO),
                                new CampRelationService(new ProcessGameObjectCampQueryDao())),
                    new RobotPathRuntimeService(new ProcessGameObjectCampQueryDao()),
                    new HeroSkillChaseService(new BattlePojoQueryDao(), new ProcessGameUnitQueryDao(),
                        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                            BattleValueFactoryServices.DAO),
                            new ProcessPositionQueryDao()));
            this.autoRemoveObjGuid = autoRemoveObjGuid;
            this.failFirstUnitSkill = failFirstUnitSkill;
        }

        @Override
        protected void processUnitHeartbeat(GameUnit unit, long nowMillis, long deltaMillis) {
            calls.add(unit.getObjectId() + ":heartbeat");
        }

        @Override
        protected void processHeroWantUseSkill(GameUnit unit, long nowMillis) {
            calls.add(unit.getObjectId() + ":want-skill");
        }

        @Override
        protected void processHeroAutoAttack(GameUnit unit, long nowMillis) {
            calls.add(unit.getObjectId() + ":auto-attack");
        }

        @Override
        protected void processHeroStandNormalAttack(GameUnit unit, long nowMillis) {
            calls.add(unit.getObjectId() + ":stand-attack");
        }

        @Override
        protected void processHeroMoveByPath(GameUnit unit, long nowMillis) {
            calls.add(unit.getObjectId() + ":move-by-path");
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

    }
}
