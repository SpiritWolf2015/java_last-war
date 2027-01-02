package com.gzc.just.play.last.war.sceneserver.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.system.HeroAiStateService;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

@DisplayName("机器人英雄 AI 组件回归（对齐 C++ CSSAI_HeroRobot）")
class HeroRobotAiStateTest {

    private Hero newHero() {
        return new Hero(1701L, 701L, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0);
    }

    @Test
    @DisplayName("英雄 AI 应可升级为机器人 AI，且升级幂等")
    void shouldPromoteHeroAiToRobotAiIdempotently() {
        Hero hero = newHero();
        HeroRobotAiState robotAi = QuerySupport.unitQuery().getBehaviorAccess(hero).ensureRobotAi(hero);
        assertNotNull(robotAi);
        assertSame(robotAi, hero.getHeroAi(), "升级后英雄持有的应是机器人 AI 组件");
        assertSame(robotAi, QuerySupport.unitQuery().getBehaviorAccess(hero).ensureRobotAi(hero), "重复升级应返回同一实例");
    }

    @Test
    @DisplayName("按路径移动：进入后应记录路径编号 / 节点 / 方向")
    void shouldManageMoveByPathOnRobotAi() {
        Hero hero = newHero();
        HeroRobotAiState robotAi = QuerySupport.unitQuery().getBehaviorAccess(hero).ensureRobotAi(hero);

        assertFalse(robotAi.isMovingByPath(), "初始不应处于按路径移动中");

        new HeroAiStateService(new com.gzc.just.play.last.war.sceneserver.battle.world.HeroAiStateWriteDao())
            .startMoveByPath(robotAi, 2, 5, false, 3234L);
        assertTrue(robotAi.isMovingByPath());
        assertEquals(2, robotAi.getPathIndex());
        assertEquals(5, robotAi.getNodeIndex());
        assertFalse(robotAi.isPathForward());
        assertEquals(3234L, robotAi.getPathMoveIssueMillis());

        new HeroAiStateService(new com.gzc.just.play.last.war.sceneserver.battle.world.HeroAiStateWriteDao())
            .stopMoveByPath(robotAi);
        assertFalse(robotAi.isMovingByPath());
    }

    @Test
    @DisplayName("按路径移动：路径编号或节点非法时不进入")
    void shouldNotStartMoveByPathWhenInvalid() {
        Hero hero = newHero();
        HeroRobotAiState robotAi = QuerySupport.unitQuery().getBehaviorAccess(hero).ensureRobotAi(hero);

        new HeroAiStateService(new com.gzc.just.play.last.war.sceneserver.battle.world.HeroAiStateWriteDao())
            .startMoveByPath(robotAi, -1, 5, false, 1000L);
        assertFalse(robotAi.isMovingByPath(), "路径编号非法时不应进入");

        new HeroAiStateService(new com.gzc.just.play.last.war.sceneserver.battle.world.HeroAiStateWriteDao())
            .startMoveByPath(robotAi, 2, -1, false, 1000L);
        assertFalse(robotAi.isMovingByPath(), "节点编号非法时不应进入");
    }

    @Test
    @DisplayName("未创建行为树时心跳不应推进上次 tick 时间")
    void shouldNotAdvanceLastTickWithoutBehaviorTree() {
        Hero hero = newHero();
        HeroRobotAiState robotAi = QuerySupport.unitQuery().getBehaviorAccess(hero).ensureRobotAi(hero);

        assertNotNull(robotAi);

        new HeroAiStateService(new com.gzc.just.play.last.war.sceneserver.battle.world.HeroAiStateWriteDao())
            .tickBehaviorTree(robotAi, 1000L);
        assertEquals(0L, robotAi.getLastTickMillis(), "无行为树时心跳应直接返回");
    }
}
