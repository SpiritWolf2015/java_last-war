package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Field;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.ai.BehaviorNode;
import com.gzc.just.play.last.war.sceneserver.ai.BehaviorTree;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

@DisplayName("RobotAiSystem：总节拍节流")
class RobotAiSystemTest {

    @Test
    @DisplayName("tick 应按 100ms battle 节拍节流")
    void tickShouldThrottleByHundredMillis() throws Exception {
        BattleSession session = new BattleSession(8821L, "robot-ai-system");
        RobotAiSystem system = new RobotAiSystem(session);

        Hero hero = new Hero(18001L, 901L, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0);
        session.registerUnit(hero);

        CountingBehaviorTree tree = new CountingBehaviorTree(hero);
        behaviorTrees(system).put(901L, tree);

        system.tick(1000L);
        system.tick(1050L);
        system.tick(1099L);
        system.tick(1100L);
        system.tick(1199L);
        system.tick(1200L);

        assertEquals(3, tree.getTickCount());
    }

    @SuppressWarnings("unchecked")
    private static ConcurrentHashMap<Long, BehaviorTree> behaviorTrees(RobotAiSystem system) throws Exception {
        Field field = RobotAiSystem.class.getDeclaredField("playerRobotBehaviorTrees");
        field.setAccessible(true);
        return (ConcurrentHashMap<Long, BehaviorTree>) field.get(system);
    }

    private static final class CountingBehaviorTree extends BehaviorTree {
        private int tickCount;

        private CountingBehaviorTree(GameUnit owner) {
            super("counting", owner, null);
        }

        @Override
        public BehaviorNode.Result tick(long currentTime) {
            tickCount++;
            return BehaviorNode.Result.SUCCESS;
        }

        private int getTickCount() {
            return tickCount;
        }
    }
}
