package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.ai.BehaviorTree;
import com.gzc.just.play.last.war.sceneserver.ai.Result;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotNodeDeps;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;

@DisplayName("RobotAiSystem：总节拍节流")
class RobotAiSystemTest {

    @Test
    @DisplayName("tick 应按 100ms battle 节拍节流")
    void tickShouldThrottleByHundredMillis() throws Exception {
        BattleSession session = BattleSessions.create(8821L, "robot-ai-system");
        RobotAiSystem system =
            new RobotAiSystem(session.getPlayerRegistry(), session.getUnitRegistry(), QuerySupport.unitQuery(),
                HeroServices.SERVICE,
                new HeroAiStateService(new com.gzc.just.play.last.war.sceneserver.battle.world.HeroAiStateWriteDao()),
                new RobotHeroBehaviorTreeService(QuerySupport.unitQuery(),
                    HeroServices.SERVICE, RobotNodeDeps.create(), new BattleTypeService(),
                    new CampRelationService(new ProcessGameObjectCampQueryDao())));

        Hero hero = new Hero(18001L, 901L, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0);
        session.getCapabilityBundle().registerUnit(hero);

        CountingBehaviorTree tree = new CountingBehaviorTree(hero);
        QuerySupport.unitQuery().getBehaviorAccess(hero).ensureRobotAi(hero).setBehaviorTree(tree);

        system.tick(1000L);
        system.tick(1050L);
        system.tick(1099L);
        system.tick(1100L);
        system.tick(1199L);
        system.tick(1200L);

        assertEquals(3, tree.getTickCount());
    }

    private static final class CountingBehaviorTree extends BehaviorTree {
        private int tickCount;

        private CountingBehaviorTree(GameUnit owner) {
            super("counting", owner, null);
        }

        @Override
        public Result tick(long currentTime) {
            tickCount++;
            return Result.SUCCESS;
        }

        private int getTickCount() {
            return tickCount;
        }
    }
}
