package com.gzc.just.play.last.war.sceneserver.ai;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("AIController：NPC 分型与巡逻/归位语义")
class AIControllerNpcStrategyTest {

    @Test
    @DisplayName("registerUnit 应按 NPCCfg 与 belongAltar 自动分配 Soldier/Wild/Building 策略")
    void shouldResolveNpcStrategyFromConfigAndBelongAltar() {
        BattleSession session = new BattleSession(21001L, "npc-strategy");
        UnitConfigManager configManager = UnitConfigManager.getInstance();

        UnitConfigManager.UnitConfig soldierCfg = new UnitConfigManager.UnitConfig();
        soldierCfg.npcCate = 2;
        configManager.registerNpcConfig(91011, soldierCfg);

        UnitConfigManager.UnitConfig buildingCfg = new UnitConfigManager.UnitConfig();
        buildingCfg.npcCate = 3;
        configManager.registerNpcConfig(91012, buildingCfg);

        UnitConfigManager.UnitConfig wildCfg = new UnitConfigManager.UnitConfig();
        wildCfg.npcCate = 1;
        configManager.registerNpcConfig(91013, wildCfg);

        NPC soldier = newNpc(51001L, 91011, GameObjectCamp.RED);
        NPC building = newNpc(51002L, 91012, GameObjectCamp.RED);
        NPC altarWild = newNpc(51003L, 91013, GameObjectCamp.RED);
        altarWild.setBelongAltar(7);

        soldier.setPosition(new Position(0, 0, 0));
        building.setPosition(new Position(5, 0, 0));
        altarWild.setPosition(new Position(10, 0, 0));

        session.registerUnit(soldier);
        session.registerUnit(building);
        session.registerUnit(altarWild);

        assertEquals(GameObjectType.SOLDIER, soldier.getObjectType());
        assertEquals(AIController.NpcStrategyType.SOLDIER, soldier.getAiController().getNpcStrategyType());

        assertEquals(GameObjectType.BUILDING, building.getObjectType());
        assertEquals(AIController.NpcStrategyType.BUILDING, building.getAiController().getNpcStrategyType());

        assertEquals(GameObjectType.MONSTER, altarWild.getObjectType(), "祭坛归属野怪仍保留 MONSTER 类型");
        assertTrue(altarWild.isSoldier(), "祭坛归属野怪应按 Soldier 语义处理");
        assertEquals(AIController.NpcStrategyType.SOLDIER, altarWild.getAiController().getNpcStrategyType());
    }

    @Test
    @DisplayName("Soldier 应沿 occupyPath 巡逻，而不是随机围绕中心点游走")
    void soldierShouldPatrolAlongOccupyPath() {
        BattleSession session = new BattleSession(21002L, "soldier-patrol");

        NPC soldier = newNpc(52001L, 92011, GameObjectCamp.RED);
        soldier.setObjectType(GameObjectType.SOLDIER);
        soldier.setPosition(new Position(0, 0, 0));
        soldier.setOccupyPath(List.of(
                new Position(20, 0, 0),
                new Position(40, 0, 0)
        ));

        AIConfig cfg = AIConfig.createSoldierDefault();
        cfg.setMoveInterval(0);
        cfg.setPatrolRadius(0f);
        cfg.setCanUseSkills(false);

        AIController controller = new AIController(soldier, cfg);
        soldier.setAiController(controller);
        session.registerUnit(soldier);

        soldier.processHeartbeat(1000L, 1000L);

        assertEquals(AIController.NpcStrategyType.SOLDIER, controller.getNpcStrategyType());
        assertTrue(soldier.getX() > 0.5f, "Soldier 首帧应沿路径向前推进");
        assertEquals(0.0, soldier.getZ(), 0.01, "路径在 X 轴上时不应发生随机 Z 偏移");
    }

    @Test
    @DisplayName("Wild 应受击后唤醒，并在超出追击半径后回出生点且清空 CurEnemyGUID")
    void wildShouldWakeOnHurtAndClearEnemyAfterReturningHome() {
        BattleSession session = new BattleSession(21003L, "wild-return-home");

        NPC wild = newNpc(53001L, 93011, GameObjectCamp.RED);
        wild.setObjectType(GameObjectType.MONSTER);
        wild.setPosition(new Position(0, 0, 0));
        wild.setWmBornPos(new Position(0, 0, 0));

        Hero enemy = new Hero(53002L, 2L, 901, "enemy", "enemy", GameObjectCamp.BLUE, 1000, 500);

        enemy.setPosition(new Position(20, 0, 0));

        AIConfig cfg = AIConfig.createWildDefault();
        cfg.setDetectionRange(100f);
        cfg.setAttackRange(5f);
        cfg.setChaseRange(30f);
        cfg.setMoveInterval(0);
        cfg.setCanUseSkills(false);

        AIController controller = new AIController(wild, cfg);
        wild.setAiController(controller);

        session.registerUnit(wild);
        session.registerUnit(enemy);

        wild.processHeartbeat(1000L, 1000L);
        assertNull(controller.getCurrentTarget(), "未受击前 Wild 不应主动开怪");

        wild.takeFinalDamage(10, enemy);
        assertEquals(enemy.getObjectId(), wild.getCurrentEnemyObjGuid());

        wild.processHeartbeat(2000L, 1000L);
        assertEquals(enemy, controller.getCurrentTarget(), "受击后 Wild 应锁定攻击者");

        wild.setPosition(new Position(40, 0, 0));
        enemy.setPosition(new Position(80, 0, 0));
        for (int i = 0; i < 15; i++) {
            wild.processHeartbeat(3000L + i * 1000L, 1000L);
        }

        assertEquals(0L, wild.getCurrentEnemyObjGuid(), "回到出生点后应清空 CurEnemyGUID");
        assertTrue(Math.abs(wild.getX()) <= 10.0, "Wild 应返回出生点附近");
    }

    @Test
    @DisplayName("Wild 被非 Hero 攻击时不应保留唤醒目标")
    void wildShouldClearEnemyGuidWhenAttackerIsNotHero() {
        BattleSession session = new BattleSession(21004L, "wild-hero-only-target");

        NPC wild = newNpc(54001L, 94011, GameObjectCamp.RED);
        wild.setObjectType(GameObjectType.MONSTER);
        wild.setPosition(new Position(0, 0, 0));

        NPC attackerNpc = newNpc(54002L, 94012, GameObjectCamp.BLUE);
        attackerNpc.setObjectType(GameObjectType.MONSTER);
        attackerNpc.setPosition(new Position(10, 0, 0));

        AIConfig cfg = AIConfig.createWildDefault();
        cfg.setDetectionRange(100f);
        cfg.setChaseRange(30f);
        cfg.setMoveInterval(0);
        cfg.setCanUseSkills(false);

        AIController controller = new AIController(wild, cfg);
        wild.setAiController(controller);

        session.registerUnit(wild);
        session.registerUnit(attackerNpc);

        wild.takeFinalDamage(10, attackerNpc);
        assertEquals(attackerNpc.getObjectId(), wild.getCurrentEnemyObjGuid(), "受击瞬间会记录来源 GUID");

        wild.processHeartbeat(1000L, 1000L);

        assertEquals(0L, wild.getCurrentEnemyObjGuid(), "Wild 仅接受 Hero 作为唤醒目标，非 Hero 来源应被清理");
        assertNull(controller.getCurrentTarget(), "非 Hero 攻击者不应成为 Wild 当前目标");
    }

    @Test
    @DisplayName("Building 即使配置允许追击/巡逻也不应发起移动")
    void buildingShouldNeverMoveEvenIfConfigAllowsChaseOrPatrol() {
        BattleSession session = new BattleSession(21005L, "building-no-move-guard");

        NPC building = newNpc(55001L, 95011, GameObjectCamp.RED);
        building.setObjectType(GameObjectType.BUILDING);
        building.setPosition(new Position(0, 0, 0));

        Hero enemy = new Hero(55002L, 3L, 902, "enemy2", "enemy2", GameObjectCamp.BLUE, 1000, 500);
        enemy.setPosition(new Position(80, 0, 0));

        AIConfig cfg = AIConfig.createDefault();
        cfg.setCanPatrol(true);
        cfg.setCanChase(true);
        cfg.setPatrolRadius(60f);
        cfg.setDetectionRange(200f);
        cfg.setAttackRange(5f);
        cfg.setChaseRange(150f);
        cfg.setMoveInterval(0);
        cfg.setCanUseSkills(false);

        AIController controller = new AIController(building, cfg);
        building.setAiController(controller);

        session.registerUnit(building);
        session.registerUnit(enemy);

        for (int i = 0; i < 8; i++) {
            building.processHeartbeat(1000L + i * 1000L, 1000L);
        }

        assertEquals(AIController.NpcStrategyType.BUILDING, controller.getNpcStrategyType());
        assertEquals(0.0, building.getX(), 0.01, "Building 不应发生 X 位移");
        assertEquals(0.0, building.getZ(), 0.01, "Building 不应发生 Z 位移");
    }

    @Test
    @DisplayName("非召唤 Building 即使有外部威胁也不应锁定 Wild 目标")
    void nonSummonedBuildingShouldIgnoreWildEvenWithThreatEntry() {
        BattleSession session = new BattleSession(21006L, "building-ignore-wild-threat");

        NPC building = newNpc(56001L, 96011, GameObjectCamp.RED);
        building.setObjectType(GameObjectType.BUILDING);
        building.setPosition(new Position(0, 0, 0));

        NPC wildEnemy = newNpc(56002L, 96012, GameObjectCamp.BLUE);
        wildEnemy.setObjectType(GameObjectType.MONSTER);
        wildEnemy.setPosition(new Position(8, 0, 0));

        AIConfig cfg = AIConfig.createBuildingDefault();
        cfg.setDetectionRange(100f);
        cfg.setAttackRange(20f);
        cfg.setCanUseSkills(false);

        AIController controller = new AIController(building, cfg);
        building.setAiController(controller);

        session.registerUnit(building);
        session.registerUnit(wildEnemy);

        controller.addThreat(wildEnemy, 999f);
        building.processHeartbeat(1000L, 1000L);

        assertNull(controller.getCurrentTarget(), "非召唤 Building 不应把 Wild 作为锁定目标");
    }

    @Test
    @DisplayName("召唤 Building 应允许锁定 Wild 目标")
    void summonedBuildingShouldAllowWildTarget() {
        BattleSession session = new BattleSession(21007L, "summoned-building-can-target-wild");

        Hero ownerHero = new Hero(57000L, 10L, 903, "owner", "owner", GameObjectCamp.RED, 1000, 500);
        ownerHero.setPosition(new Position(0, 0, -5));

        NPC summonedBuilding = newNpc(57001L, 97011, GameObjectCamp.RED);
        summonedBuilding.setObjectType(GameObjectType.BUILDING);
        summonedBuilding.setMasterGuid(ownerHero.getObjectId());
        summonedBuilding.setPosition(new Position(0, 0, 0));

        NPC wildEnemy = newNpc(57002L, 97012, GameObjectCamp.BLUE);
        wildEnemy.setObjectType(GameObjectType.MONSTER);
        wildEnemy.setPosition(new Position(8, 0, 0));

        AIConfig cfg = AIConfig.createBuildingDefault();
        cfg.setDetectionRange(100f);
        cfg.setAttackRange(20f);
        cfg.setCanUseSkills(false);

        AIController controller = new AIController(summonedBuilding, cfg);
        summonedBuilding.setAiController(controller);

        session.registerUnit(ownerHero);
        session.registerUnit(summonedBuilding);
        session.registerUnit(wildEnemy);

        summonedBuilding.processHeartbeat(1000L, 1000L);

        assertEquals(wildEnemy, controller.getCurrentTarget(), "召唤 Building 应允许锁定 Wild 目标");
    }

    private static NPC newNpc(long objectId, int npcTypeId, GameObjectCamp camp) {


        return new NPC(objectId, npcTypeId, "npc-" + npcTypeId, camp, 1000, 0, 30, 10, 4) {
            @Override
            protected void processAI(long currentTime, long deltaTime) {
            }
        };
    }
}
