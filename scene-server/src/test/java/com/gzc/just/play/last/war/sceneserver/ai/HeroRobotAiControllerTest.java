package com.gzc.just.play.last.war.sceneserver.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.world.HeroMoveByPathRuntime;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

@DisplayName("机器人英雄 AI 组件回归（对齐 C++ CSSAI_HeroRobot）")
class HeroRobotAiControllerTest {

    private Hero newHero() {
        return new Hero(1701L, 701L, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0);
    }

    @Test
    @DisplayName("英雄 AI 应可升级为机器人 AI，且升级幂等")
    void shouldPromoteHeroAiToRobotAiIdempotently() {
        Hero hero = newHero();
        HeroRobotAiController robotAi = hero.ensureRobotAi();
        assertNotNull(robotAi);
        assertSame(robotAi, hero.getHeroAi(), "升级后英雄持有的应是机器人 AI 组件");
        assertSame(robotAi, hero.ensureRobotAi(), "重复升级应返回同一实例");
    }

    @Test
    @DisplayName("按路径移动运行态应挂在机器人 AI 上")
    void shouldManageMoveByPathOnRobotAi() {
        HeroRobotAiController robotAi = newHero().ensureRobotAi();

        assertNull(robotAi.getMoveByPath(), "初始不应处于按路径移动中");

        robotAi.setMoveByPath(2, 5, false, 3234L);
        HeroMoveByPathRuntime moveByPath = robotAi.getMoveByPath();
        assertNotNull(moveByPath);
        assertEquals(2, moveByPath.getPathIndex());
        assertEquals(5, moveByPath.getNodeIndex());
        assertEquals(false, moveByPath.isForward());
        assertEquals(3234L, moveByPath.getLastMoveIssueTimeMillis());

        robotAi.clearMoveByPath();
        assertNull(robotAi.getMoveByPath());
    }

    @Test
    @DisplayName("路径编号或节点非法时不建立按路径移动运行态")
    void shouldNotBuildMoveByPathWhenInvalid() {
        HeroRobotAiController robotAi = newHero().ensureRobotAi();

        robotAi.setMoveByPath(-1, 5, false, 1000L);
        assertNull(robotAi.getMoveByPath(), "路径编号非法时不应建立运行态");

        robotAi.setMoveByPath(2, -1, false, 1000L);
        assertNull(robotAi.getMoveByPath(), "节点编号非法时不应建立运行态");
    }

    @Test
    @DisplayName("未创建行为树时心跳不应推进上次 tick 时间")
    void shouldNotAdvanceLastTickWithoutBehaviorTree() {
        HeroRobotAiController robotAi = newHero().ensureRobotAi();

        assertNull(robotAi.getBehaviorTree(), "初始不应有行为树");

        robotAi.tickBehaviorTree(1000L);
        assertEquals(0L, robotAi.getLastTickMillis(), "无行为树时心跳应直接返回");
    }
}
