package com.gzc.just.play.last.war.sceneserver.ai;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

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
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.process.AiBehaviorService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPositionQueryDao;

@DisplayName("AiBehaviorService：目标选择/追击边界")
class AiBehaviorServiceChaseBoundaryTest {

    @Test
    @DisplayName("canChase=false 时，不应锁定 attackRange 外目标，也不应追击移动")
    void shouldNotSelectOrChaseWhenCanChaseFalse() {
        BattleSession session = BattleSessions.create(1999L, "ai-chase-boundary");

        long ownerGuid = 3001L;
        long enemyGuid = 3002L;

        Hero owner = new Hero(ownerGuid, 901L, 1, "O", "o", GameObjectCamp.CAMP_1, 1000, 500);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(owner,
            new Position(0, 0, 0));

        Hero enemy = new Hero(enemyGuid, 902L, 2, "E", "e", GameObjectCamp.CAMP_2, 1000, 500);
        // 距离=8（attackRange=5 之外，但在 detectionRange 内）
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(enemy,
            new Position(8, 0, 0));

        AIConfig cfg = new AiConfigFactory().createDefault();
        cfg.setCanPatrol(false);
        cfg.setCanChase(false);
        cfg.setDetectionRange(100f);
        cfg.setAttackRange(5f);
        cfg.setChaseRange(10f);

        AiBehaviorService ai = new AiBehaviorService(owner, cfg, RobotNodeDeps.create(), new ProcessGameUnitQueryDao(),
                new GameUnitWriteDao(new SkillStateAccessImpl()), new ProcessPositionQueryDao());
        new GameUnitWriteDao(new SkillStateAccessImpl()).setAiController(owner, ai);

        session.getCapabilityBundle().registerUnit(owner);
        session.getCapabilityBundle().registerUnit(enemy);

        long now = 1000L;
        ai.heartBeat(now, 50);

        assertNull(ai.getCurrentTarget(), "canChase=false 时不应锁定 attackRange 外目标");
        assertFalse(QuerySupport.unitQuery().isMoving(owner), "canChase=false 时不应追击移动");

        session.getCapabilityBundle().unregisterUnit(ownerGuid, "end");
        session.getCapabilityBundle().unregisterUnit(enemyGuid, "end");
    }
}
