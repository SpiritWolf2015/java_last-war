package com.gzc.just.play.last.war.sceneserver.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotNodeDeps;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.system.AIConfig;
import com.gzc.just.play.last.war.sceneserver.battle.system.AiConfigFactory;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePojoQueryDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillTargetCate;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfig;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.process.AiBehaviorService;
import com.gzc.just.play.last.war.sceneserver.process.NpcAiKindService;
import com.gzc.just.play.last.war.sceneserver.process.NpcService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessNpcQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPositionQueryDao;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillType;

@DisplayName("AiBehaviorService：NPC 分型与巡逻/归位语义")
class AiBehaviorServiceNpcStrategyTest {

    private static final class StateAwareNpc extends NPC {
        private boolean casting;

        private boolean stunned;

        private StateAwareNpc(long objectId, int npcTypeId, String name, GameObjectCamp camp) {
            this(objectId, npcTypeId, name, camp, null);
        }

        private StateAwareNpc(long objectId, int npcTypeId, String name, GameObjectCamp camp,
            BattleSession session) {
            super(objectId, npcTypeId, name, camp, 1000, 0, 30, 10, 4,
                session.getCapabilityBundle());
        }

        public boolean isCasting() {
            return casting;
        }

        @Override
        public boolean isStunned() {
            return stunned;
        }

        private void setCastingFlag(boolean casting) {
            this.casting = casting;
            setSkillSyncState(casting
                ? com.gzc.just.play.last.war.sceneserver.skill.SkillState.USING
                : com.gzc.just.play.last.war.sceneserver.skill.SkillState.FREE);
        }

        private void setStunnedFlag(boolean stunned) {
            this.stunned = stunned;
        }
    }

    @Test
    @DisplayName("registerUnit 应按 NPCCfg 与 belongAltar 自动分配 Soldier/Wild/Building 策略")
    void shouldResolveNpcStrategyFromConfigAndBelongAltar() {
        BattleSession session = BattleSessions.create(21001L, "npc-strategy");
        UnitConfigManager configManager = session.getCapabilityBundle().getUnitConfig();

        UnitConfig soldierCfg = new UnitConfig();
        soldierCfg.npcCate = 2;
        configManager.registerNpcConfig(91011, soldierCfg);

        UnitConfig buildingCfg = new UnitConfig();
        buildingCfg.npcCate = 3;
        configManager.registerNpcConfig(91012, buildingCfg);

        UnitConfig wildCfg = new UnitConfig();
        wildCfg.npcCate = 1;
        configManager.registerNpcConfig(91013, wildCfg);

        NPC soldier = newNpc(51001L, 91011, GameObjectCamp.CAMP_1, session);
        NPC building = newNpc(51002L, 91012, GameObjectCamp.CAMP_1, session);
        NPC altarWild = newNpc(51003L, 91013, GameObjectCamp.CAMP_1, session);
        altarWild.setBelongAltar(7);

        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(soldier,
            new Position(0, 0, 0));
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(building,
            new Position(5, 0, 0));
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(altarWild,
            new Position(10, 0, 0));

        session.getCapabilityBundle().registerUnit(soldier);
        session.getCapabilityBundle().registerUnit(building);
        session.getCapabilityBundle().registerUnit(altarWild);

        assertEquals(GameObjectType.SOLDIER, soldier.getObjectType());
        assertEquals(NpcStrategyType.SOLDIER, QuerySupport.unitQuery().getAiController(soldier).getNpcStrategyType());

        assertEquals(GameObjectType.BUILDING, building.getObjectType());
        assertEquals(NpcStrategyType.BUILDING,
            QuerySupport.unitQuery().getAiController(building).getNpcStrategyType());

        assertEquals(GameObjectType.MONSTER, altarWild.getObjectType(), "祭坛归属野怪仍保留 MONSTER 类型");
        assertTrue(new NpcAiKindService(new NpcService(new BattlePojoQueryDao(), new ProcessNpcQueryDao(),
            new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO),
            new ProcessNpcQueryDao(), new ProcessGameUnitQueryDao()).isSoldier(altarWild),
            "祭坛归属野怪应按 Soldier 语义处理");
        assertEquals(NpcStrategyType.SOLDIER,
            QuerySupport.unitQuery().getAiController(altarWild).getNpcStrategyType());
    }

    @Test
    @DisplayName("Soldier 应沿 occupyPath 巡逻，而不是随机围绕中心点游走")
    void soldierShouldPatrolAlongOccupyPath() {
        BattleSession session = BattleSessions.create(21002L, "soldier-patrol");

        NPC soldier = newNpc(52001L, 92011, GameObjectCamp.CAMP_1, session);
        soldier.setObjectType(GameObjectType.SOLDIER);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(soldier,
            new Position(0, 0, 0));
        new NpcService(new BattlePojoQueryDao(), new ProcessNpcQueryDao(),
            new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO).setOccupyPath(soldier, List.of(
            new Position(20, 0, 0),
            new Position(40, 0, 0)));

        AIConfig cfg = new AiConfigFactory().createSoldierDefault();
        cfg.setMoveInterval(0);
        cfg.setPatrolRadius(0f);
        cfg.setCanUseSkills(false);

        AiBehaviorService controller = new AiBehaviorService(soldier, cfg, RobotNodeDeps.create(),
            new ProcessGameUnitQueryDao(), new GameUnitWriteDao(new SkillStateAccessImpl()),
                new ProcessPositionQueryDao());
        new GameUnitWriteDao(new SkillStateAccessImpl()).setAiController(soldier, controller);
        session.getCapabilityBundle().registerUnit(soldier);

        // 第一次心跳：AI 决策沿 occupyPath 巡逻，设置 moving=true 和 moveTarget
        QuerySupport.unitQuery().getCombatAccess(soldier).onHeartBeat(soldier, 1000L, 1000L);
        // 第二次心跳：应用第一次心跳中 AI 决定的移动，位置才会实际更新
        QuerySupport.unitQuery().getCombatAccess(soldier).onHeartBeat(soldier, 2000L, 1000L);

        assertEquals(NpcStrategyType.SOLDIER, controller.getNpcStrategyType());
        assertTrue((float) soldier.getPosX() > 0.5f, "Soldier 应在两次心跳内沿路径向前推进");
        assertEquals(0.0, (float) soldier.getPosZ(), 0.01, "路径在 X 轴上时不应发生随机 Z 偏移");
    }

    @Test
    @DisplayName("Wild 应受击后唤醒，并在超出追击半径后回出生点且清空 CurEnemyGUID")
    void wildShouldWakeOnHurtAndClearEnemyAfterReturningHome() {
        BattleSession session = BattleSessions.create(21003L, "wild-return-home");

        NPC wild = newNpc(53001L, 93011, GameObjectCamp.CAMP_1, session);
        wild.setObjectType(GameObjectType.MONSTER);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(wild,
            new Position(0, 0, 0));
        new NpcService(new BattlePojoQueryDao(), new ProcessNpcQueryDao(),
            new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO).setWmBornPos(wild, new Position(0, 0, 0));

        Hero enemy = new Hero(53002L, 2L, 901, "enemy", "enemy", GameObjectCamp.CAMP_2, 1000, 500,
            session.getCapabilityBundle());

        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(enemy,
            new Position(20, 0, 0));

        AIConfig cfg = new AiConfigFactory().createWildDefault();
        cfg.setDetectionRange(100f);
        cfg.setAttackRange(5f);
        cfg.setChaseRange(30f);
        cfg.setMoveInterval(0);
        cfg.setCanUseSkills(false);

        AiBehaviorService controller = new AiBehaviorService(wild, cfg, RobotNodeDeps.create(),
            new ProcessGameUnitQueryDao(), new GameUnitWriteDao(new SkillStateAccessImpl()),
                new ProcessPositionQueryDao());
        new GameUnitWriteDao(new SkillStateAccessImpl()).setAiController(wild, controller);

        session.getCapabilityBundle().registerUnit(wild);
        session.getCapabilityBundle().registerUnit(enemy);

        QuerySupport.unitQuery().getCombatAccess(wild).onHeartBeat(wild, 1000L, 1000L);
        assertNull(controller.getCurrentTarget(), "未受击前 Wild 不应主动开怪");

        QuerySupport.unitQuery().getCombatAccess(wild).takeFinalDamage(wild, 10, enemy);
        assertEquals(enemy.getObjectId(), wild.getCurrentEnemyObjGuid());

        QuerySupport.unitQuery().getCombatAccess(wild).onHeartBeat(wild, 2000L, 1000L);
        assertEquals(enemy, controller.getCurrentTarget(), "受击后 Wild 应锁定攻击者");

        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(wild,
            new Position(40, 0, 0));
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(enemy,
            new Position(80, 0, 0));
        for (int i = 0; i < 15; i++) {
            QuerySupport.unitQuery().getCombatAccess(wild).onHeartBeat(wild, 3000L + i * 1000L, 1000L);
        }

        assertEquals(0L, wild.getCurrentEnemyObjGuid(), "回到出生点后应清空 CurEnemyGUID");
        assertTrue(Math.abs((float) wild.getPosX()) <= 10.0, "Wild 应返回出生点附近");
    }

    @Test
    @DisplayName("Wild 被非 Hero 攻击时不应保留唤醒目标")
    void wildShouldClearEnemyGuidWhenAttackerIsNotHero() {
        BattleSession session = BattleSessions.create(21004L, "wild-hero-only-target");

        NPC wild = newNpc(54001L, 94011, GameObjectCamp.CAMP_1, session);
        wild.setObjectType(GameObjectType.MONSTER);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(wild,
            new Position(0, 0, 0));

        NPC attackerNpc = newNpc(54002L, 94012, GameObjectCamp.CAMP_2, session);
        attackerNpc.setObjectType(GameObjectType.MONSTER);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(attackerNpc,
            new Position(10, 0, 0));

        AIConfig cfg = new AiConfigFactory().createWildDefault();
        cfg.setDetectionRange(100f);
        cfg.setChaseRange(30f);
        cfg.setMoveInterval(0);
        cfg.setCanUseSkills(false);

        AiBehaviorService controller = new AiBehaviorService(wild, cfg, RobotNodeDeps.create(),
            new ProcessGameUnitQueryDao(), new GameUnitWriteDao(new SkillStateAccessImpl()),
                new ProcessPositionQueryDao());
        new GameUnitWriteDao(new SkillStateAccessImpl()).setAiController(wild, controller);

        session.getCapabilityBundle().registerUnit(wild);
        session.getCapabilityBundle().registerUnit(attackerNpc);

        QuerySupport.unitQuery().getCombatAccess(wild).takeFinalDamage(wild, 10, attackerNpc);
        assertEquals(attackerNpc.getObjectId(), wild.getCurrentEnemyObjGuid(), "受击瞬间会记录来源 GUID");

        QuerySupport.unitQuery().getCombatAccess(wild).onHeartBeat(wild, 1000L, 1000L);

        assertEquals(0L, wild.getCurrentEnemyObjGuid(), "Wild 仅接受 Hero 作为唤醒目标，非 Hero 来源应被清理");
        assertNull(controller.getCurrentTarget(), "非 Hero 攻击者不应成为 Wild 当前目标");
    }

    @Test
    @DisplayName("Building 即使配置允许追击/巡逻也不应发起移动")
    void buildingShouldNeverMoveEvenIfConfigAllowsChaseOrPatrol() {
        BattleSession session = BattleSessions.create(21005L, "building-no-move-guard");

        NPC building = newNpc(55001L, 95011, GameObjectCamp.CAMP_1, session);
        building.setObjectType(GameObjectType.BUILDING);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(building,
            new Position(0, 0, 0));

        Hero enemy = new Hero(55002L, 3L, 902, "enemy2", "enemy2", GameObjectCamp.CAMP_2, 1000, 500,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(enemy,
            new Position(80, 0, 0));

        AIConfig cfg = new AiConfigFactory().createDefault();
        cfg.setCanPatrol(true);
        cfg.setCanChase(true);
        cfg.setPatrolRadius(60f);
        cfg.setDetectionRange(200f);
        cfg.setAttackRange(5f);
        cfg.setChaseRange(150f);
        cfg.setMoveInterval(0);
        cfg.setCanUseSkills(false);

        AiBehaviorService controller = new AiBehaviorService(building, cfg, RobotNodeDeps.create(),
            new ProcessGameUnitQueryDao(), new GameUnitWriteDao(new SkillStateAccessImpl()),
                new ProcessPositionQueryDao());
        new GameUnitWriteDao(new SkillStateAccessImpl()).setAiController(building, controller);

        session.getCapabilityBundle().registerUnit(building);
        session.getCapabilityBundle().registerUnit(enemy);

        for (int i = 0; i < 8; i++) {
            QuerySupport.unitQuery().getCombatAccess(building).onHeartBeat(building, 1000L + i * 1000L, 1000L);
        }

        assertEquals(NpcStrategyType.BUILDING, controller.getNpcStrategyType());
        assertEquals(0.0, (float) building.getPosX(), 0.01, "Building 不应发生 X 位移");
        assertEquals(0.0, (float) building.getPosZ(), 0.01, "Building 不应发生 Z 位移");
    }

    @Test
    @DisplayName("非召唤 Building 即使有外部威胁也不应锁定 Wild 目标")
    void nonSummonedBuildingShouldIgnoreWildEvenWithThreatEntry() {
        BattleSession session = BattleSessions.create(21006L, "building-ignore-wild-threat");

        NPC building = newNpc(56001L, 96011, GameObjectCamp.CAMP_1, session);
        building.setObjectType(GameObjectType.BUILDING);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(building,
            new Position(0, 0, 0));

        NPC wildEnemy = newNpc(56002L, 96012, GameObjectCamp.CAMP_2, session);
        wildEnemy.setObjectType(GameObjectType.MONSTER);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(wildEnemy,
            new Position(8, 0, 0));

        AIConfig cfg = new AiConfigFactory().createBuildingDefault();
        cfg.setDetectionRange(100f);
        cfg.setAttackRange(20f);
        cfg.setCanUseSkills(false);

        AiBehaviorService controller = new AiBehaviorService(building, cfg, RobotNodeDeps.create(),
            new ProcessGameUnitQueryDao(), new GameUnitWriteDao(new SkillStateAccessImpl()),
                new ProcessPositionQueryDao());
        new GameUnitWriteDao(new SkillStateAccessImpl()).setAiController(building, controller);

        session.getCapabilityBundle().registerUnit(building);
        session.getCapabilityBundle().registerUnit(wildEnemy);

        controller.addThreat(wildEnemy, 999f);
        QuerySupport.unitQuery().getCombatAccess(building).onHeartBeat(building, 1000L, 1000L);

        assertNull(controller.getCurrentTarget(), "非召唤 Building 不应把 Wild 作为锁定目标");
    }

    @Test
    @DisplayName("召唤 Building 应允许锁定 Wild 目标")
    void summonedBuildingShouldAllowWildTarget() {
        BattleSession session = BattleSessions.create(21007L, "summoned-building-can-target-wild");

        Hero ownerHero = new Hero(57000L, 10L, 903, "owner", "owner", GameObjectCamp.CAMP_1, 1000, 500,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(ownerHero,
            new Position(0, 0, -5));

        NPC summonedBuilding = newNpc(57001L, 97011, GameObjectCamp.CAMP_1, session);
        summonedBuilding.setObjectType(GameObjectType.BUILDING);
        summonedBuilding.setMasterGuid(ownerHero.getObjectId());
        new GameObjectService(new ProcessGameObjectQueryDao(),
            new GameObjectWriteDao(), BattleValueFactoryServices.DAO).setPosition(summonedBuilding, new Position(0,
                0, 0));

        NPC wildEnemy = newNpc(57002L, 97012, GameObjectCamp.CAMP_2, session);
        wildEnemy.setObjectType(GameObjectType.MONSTER);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(wildEnemy,
            new Position(8, 0, 0));

        AIConfig cfg = new AiConfigFactory().createBuildingDefault();
        cfg.setDetectionRange(100f);
        cfg.setAttackRange(20f);
        cfg.setCanUseSkills(false);

        AiBehaviorService controller = new AiBehaviorService(summonedBuilding, cfg, RobotNodeDeps.create(),
            new ProcessGameUnitQueryDao(), new GameUnitWriteDao(new SkillStateAccessImpl()),
                new ProcessPositionQueryDao());
        new GameUnitWriteDao(new SkillStateAccessImpl()).setAiController(summonedBuilding,
            controller);

        session.getCapabilityBundle().registerUnit(ownerHero);
        session.getCapabilityBundle().registerUnit(summonedBuilding);
        session.getCapabilityBundle().registerUnit(wildEnemy);

        QuerySupport.unitQuery().getCombatAccess(summonedBuilding).onHeartBeat(summonedBuilding, 1000L, 1000L);

        assertEquals(wildEnemy, controller.getCurrentTarget(), "召唤 Building 应允许锁定 Wild 目标");
    }

    @Test
    @DisplayName("可见目标应保留 threat 基线，离场旧 threat 应自然衰减并清表")
    void threatDecayShouldKeepVisibleTargetAndClearStaleEntry() {
        BattleSession session = BattleSessions.create(21008L, "npc-threat-decay");

        NPC owner = newNpc(58001L, 98011, GameObjectCamp.CAMP_1, session);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(owner,
            new Position(0, 0, 0));

        Hero enemy = new Hero(58002L, 20L, 904, "enemy", "enemy", GameObjectCamp.CAMP_2, 1000, 500,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(enemy,
            new Position(6, 0, 0));

        AIConfig cfg = new AiConfigFactory().createDefault();
        cfg.setCanPatrol(false);
        cfg.setCanChase(false);
        cfg.setCanUseSkills(false);
        cfg.setDetectionRange(30f);
        cfg.setAttackRange(10f);
        cfg.setThreatDecayRate(0.1f);

        AiBehaviorService controller = new AiBehaviorService(owner, cfg, RobotNodeDeps.create(),
            new ProcessGameUnitQueryDao(), new GameUnitWriteDao(new SkillStateAccessImpl()),
                new ProcessPositionQueryDao());
        new GameUnitWriteDao(new SkillStateAccessImpl()).setAiController(owner, controller);

        session.getCapabilityBundle().registerUnit(owner);
        session.getCapabilityBundle().registerUnit(enemy);

        QuerySupport.unitQuery().getCombatAccess(owner).onHeartBeat(owner, 1000L, 100L);
        Float visibleThreat = controller.getThreatTable().get(enemy);
        assertNotNull(visibleThreat, "可见目标应写入 threatTable");
        assertTrue(visibleThreat > 0f, "可见目标应保留正向 threat 基线");
        assertEquals(enemy, controller.getCurrentTarget(), "可见目标不应被衰减到不可选");

        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(enemy,
            new Position(200, 0, 0));
        for (int i = 0; i < 4; i++) {
            QuerySupport.unitQuery().getCombatAccess(owner).onHeartBeat(owner, 2000L + i * 100L, 100L);
        }

        assertTrue(controller.getThreatTable().isEmpty(), "离场旧目标的 threat 应衰减到阈值以下并清表");
        assertNull(controller.getCurrentTarget(), "旧目标离场后不应残留 currentTarget");
    }

    @Test
    @DisplayName("NPC 技能选择应优先 self/no-target 特殊技能，而不是依赖 HashMap 顺序")
    void npcShouldPrioritizeSpecialSelfSkillOverPlainEnemySkill() {
        BattleSession session = BattleSessions.create(21009L, "npc-special-skill-priority");

        NPC owner = newNpc(59001L, 99011, GameObjectCamp.CAMP_1, session);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(owner,
            new Position(0, 0, 0));

        Hero enemy = new Hero(59002L, 21L, 905, "enemy", "enemy", GameObjectCamp.CAMP_2, 1000, 500,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(enemy,
            new Position(5, 0, 0));

        AIConfig cfg = new AiConfigFactory().createDefault();
        cfg.setCanPatrol(false);
        cfg.setCanChase(false);
        cfg.setCanUseSkills(true);
        cfg.setSkillUseProbability(1.0f);
        cfg.setSkillInterval(0L);
        cfg.setAttackInterval(999999L);
        cfg.setDetectionRange(30f);
        cfg.setAttackRange(10f);

        AiBehaviorService controller = new AiBehaviorService(owner, cfg, RobotNodeDeps.create(),
            new ProcessGameUnitQueryDao(), new GameUnitWriteDao(new SkillStateAccessImpl()),
                new ProcessPositionQueryDao());
        new GameUnitWriteDao(new SkillStateAccessImpl()).setAiController(owner, controller);

        session.getCapabilityBundle().registerUnit(owner);
        session.getCapabilityBundle().registerUnit(enemy);

        var skillManager = session.getCapabilityBundle().getSkillManager(owner.getObjectId());
        assertNotNull(skillManager, "注册 NPC 后应初始化 UnitSkillManagerAccess");
        skillManager.learnSkill(new Skill(enemySkill(99101), owner, QuerySupport.access()));
        skillManager.learnSkill(new Skill(selfSpecialSkill(99102), owner, QuerySupport.access()));

        QuerySupport.unitQuery().getCombatAccess(owner).onHeartBeat(owner, 1000L, 100L);

        Skill lastCasted = skillManager.getLastCastedSkill();
        assertNotNull(lastCasted, "应至少释放一个技能");
        assertEquals(99102, lastCasted.getSkillId(), "self/no-target 特殊技能应先于普通对敌技能释放");
    }

    @Test
    @DisplayName("CASTING/STUNNED 应覆盖运行态，并在恢复后回到 COMBAT")
    void castingAndStunnedShouldTemporarilyOverrideCombatState() {
        BattleSession session = BattleSessions.create(21010L, "npc-state-boundary");

        StateAwareNpc owner = new StateAwareNpc(60001L, 100011, "state-aware", GameObjectCamp.CAMP_1, session);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(owner,
            new Position(0, 0, 0));

        Hero enemy = new Hero(60002L, 22L, 906, "enemy", "enemy", GameObjectCamp.CAMP_2, 1000, 500,
            session.getCapabilityBundle());
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(enemy,
            new Position(5, 0, 0));

        AIConfig cfg = new AiConfigFactory().createDefault();
        cfg.setCanPatrol(false);
        cfg.setCanChase(false);
        cfg.setCanUseSkills(false);
        cfg.setAttackInterval(999999L);
        cfg.setDetectionRange(30f);
        cfg.setAttackRange(10f);

        AiBehaviorService controller = new AiBehaviorService(owner, cfg, RobotNodeDeps.create(),
            new ProcessGameUnitQueryDao(), new GameUnitWriteDao(new SkillStateAccessImpl()),
                new ProcessPositionQueryDao());
        new GameUnitWriteDao(new SkillStateAccessImpl()).setAiController(owner, controller);

        session.getCapabilityBundle().registerUnit(owner);
        session.getCapabilityBundle().registerUnit(enemy);

        QuerySupport.unitQuery().getCombatAccess(owner).onHeartBeat(owner, 100L, 50L);
        assertEquals(AIState.COMBAT, controller.getCurrentState(), "进入攻击距离后应先进入 COMBAT");

        owner.setCastingFlag(true);
        QuerySupport.unitQuery().getCombatAccess(owner).onHeartBeat(owner, 200L, 50L);
        assertEquals(AIState.CASTING, controller.getCurrentState(), "运行中施法应覆盖为 CASTING");

        owner.setCastingFlag(false);
        QuerySupport.unitQuery().getCombatAccess(owner).onHeartBeat(owner, 300L, 50L);
        assertEquals(AIState.COMBAT, controller.getCurrentState(), "施法结束后应恢复到 COMBAT");

        owner.setStunnedFlag(true);
        QuerySupport.unitQuery().getCombatAccess(owner).onHeartBeat(owner, 400L, 50L);
        assertEquals(AIState.STUNNED, controller.getCurrentState(), "眩晕期间应切到 STUNNED");

        owner.setStunnedFlag(false);
        QuerySupport.unitQuery().getCombatAccess(owner).onHeartBeat(owner, 500L, 50L);
        assertEquals(AIState.COMBAT, controller.getCurrentState(), "眩晕恢复后应重新回到 COMBAT");
    }

    private static SkillConfig enemySkill(int skillId) {
        SkillConfig cfg = new SkillConfig(skillId, "enemy-skill-" + skillId,
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setSkillType(SkillType.SINGLE_TARGET);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setCooldownTime(0);
        cfg.setCastRange(15f);
        cfg.setCanTargetEnemy(true);
        cfg.setRequiresTarget(true);
        cfg.setInstant(true);
        cfg.setPrepareDuration(0);
        cfg.setReleaseDuration(0);
        cfg.setUsingDuration(0);
        cfg.setLastingDuration(0);
        return cfg;
    }

    private static SkillConfig selfSpecialSkill(int skillId) {
        SkillConfig cfg = new SkillConfig(skillId, "self-special-" + skillId,
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(),
                new SkillTypeService());
        cfg.setSkillType(SkillType.UTILITY);
        cfg.setManaCost(0);
        cfg.setHealthCost(0);
        cfg.setCooldownTime(0);
        cfg.setCastRange(0f);
        cfg.setInstant(true);
        cfg.setPrepareDuration(0);
        cfg.setReleaseDuration(0);
        cfg.setUsingDuration(0);
        cfg.setLastingDuration(0);
        cfg.setSkillTargetCate(SkillTargetCate.SELF);
        return cfg;
    }

    private static NPC newNpc(long objectId, int npcTypeId, GameObjectCamp camp, BattleSession session) {

        return new NPC(objectId, npcTypeId, "npc-" + npcTypeId, camp, 1000, 0, 30, 10, 4,
            session.getCapabilityBundle()) {
            // 匿名内部类
        };
    }
}
