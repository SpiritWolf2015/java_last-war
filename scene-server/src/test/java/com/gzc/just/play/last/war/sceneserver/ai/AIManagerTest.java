package com.gzc.just.play.last.war.sceneserver.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotNodeDeps;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.system.AIConfig;
import com.gzc.just.play.last.war.sceneserver.battle.system.AiConfigFactory;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.process.AiBehaviorService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPositionQueryDao;

@DisplayName("AI管理器测试")
class AIManagerTest {

    @Test
    @DisplayName("AiBehaviorService：同一 BattleSession 内能发现敌人并发起追击移动")
    void testAiControllerDetectEnemyAndChase() {
        BattleSession session = BattleSessions.create(1L, "ai-test");

        NPC owner = new NPC(1001L, 1, "owner", GameObjectCamp.CAMP_2, 200, 0, 20, 5, 4,
            session.getCapabilityBundle()) {
            // 匿名内部类，NPC不再是抽象类，无需实现processAI
        };

        NPC enemy = new NPC(1002L, 2, "enemy", GameObjectCamp.CAMP_1, 200, 0, 20, 5, 4,
            session.getCapabilityBundle()) {
            // 匿名内部类
        };

        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(owner,
            new Position(0, 0, 0));
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(enemy,
            new Position(200, 0, 0)); // 在 detectionRange 内，但不在 attackRange 内

        AIConfig cfg = new AiConfigFactory().createDefault();
        cfg.setDetectionRange(300.0f);
        cfg.setAttackRange(50.0f);
        cfg.setChaseRange(400.0f);
        cfg.setMoveInterval(0);
        cfg.setCanUseSkills(false);
        cfg.setCanPatrol(false);

        AiBehaviorService controller = new AiBehaviorService(owner, cfg, RobotNodeDeps.create(),
            new ProcessGameUnitQueryDao(), new GameUnitWriteDao(new SkillStateAccessImpl()),
                new ProcessPositionQueryDao());
        new GameUnitWriteDao(new SkillStateAccessImpl()).setAiController(owner, controller);

        session.getCapabilityBundle().registerUnit(owner);
        session.getCapabilityBundle().registerUnit(enemy);

        long now = System.currentTimeMillis();
        QuerySupport.unitQuery().getCombatAccess(owner).onHeartBeat(owner, now, 50);

        assertTrue(controller.getEnemiesInRange().contains(enemy), "enemy 应出现在 enemiesInRange 中");
        assertEquals(enemy, controller.getCurrentTarget(), "应锁定 enemy 作为当前目标（用于追击/战斗）");
        assertTrue(QuerySupport.unitQuery().isMoving(owner), "目标在攻击距离外时应发起 MoveTar 追击（moving=true）");
    }
}
