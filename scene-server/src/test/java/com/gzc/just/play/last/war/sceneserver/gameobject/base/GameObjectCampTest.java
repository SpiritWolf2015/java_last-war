package com.gzc.just.play.last.war.sceneserver.gameobject.base;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectCampService;

/**
 * 测试 GameObjectCamp 枚举的 fromCode 方法。
 * 对齐 C++ 的 EGameObjectCamp 枚举定义。
 */
public class GameObjectCampTest {

    @Test
    void testFromCodeForAllEnemy() {
        // 对应 C++ 的 eGOCamp_AllEnemy = -1
        GameObjectCamp camp =
            new GameObjectCampService(new com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectCampQueryDao())
                .fromCode(-1);
        assertEquals(GameObjectCamp.ALL_ENEMY, camp);
    }

    @Test
    void testFromCodeForAllPeace() {
        // 对应 C++ 的 eGOCamp_AllPeace = 0
        GameObjectCamp camp =
            new GameObjectCampService(new com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectCampQueryDao())
                .fromCode(0);
        assertEquals(GameObjectCamp.ALL_PEACE, camp);
    }

    @Test
    void testFromCodeForCamp1() {
        // 对应 C++ 的 eGOCamp_1
        GameObjectCamp camp =
            new GameObjectCampService(new com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectCampQueryDao())
                .fromCode(1);
        assertEquals(GameObjectCamp.CAMP_1, camp);
    }

    @Test
    void testFromCodeForCamp2() {
        // 对应 C++ 的 eGOCamp_2
        GameObjectCamp camp =
            new GameObjectCampService(new com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectCampQueryDao())
                .fromCode(2);
        assertEquals(GameObjectCamp.CAMP_2, camp);
    }

    @Test
    void testFromCodeForCamp3() {
        // 对应 C++ 的 eGOCamp_3
        GameObjectCamp camp =
            new GameObjectCampService(new com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectCampQueryDao())
                .fromCode(3);
        assertEquals(GameObjectCamp.CAMP_3, camp);
    }

    @Test
    void testFromCodeForCamp4() {
        // 对应 C++ 的 eGOCamp_4
        GameObjectCamp camp =
            new GameObjectCampService(new com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectCampQueryDao())
                .fromCode(4);
        assertEquals(GameObjectCamp.CAMP_4, camp);
    }

    @Test
    void testFromCodeForCamp5() {
        // 对应 C++ 的 eGOCamp_5
        GameObjectCamp camp =
            new GameObjectCampService(new com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectCampQueryDao())
                .fromCode(5);
        assertEquals(GameObjectCamp.CAMP_5, camp);
    }

    @Test
    void testFromCodeForCamp6() {
        // 对应 C++ 的 eGOCamp_6
        GameObjectCamp camp =
            new GameObjectCampService(new com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectCampQueryDao())
                .fromCode(6);
        assertEquals(GameObjectCamp.CAMP_6, camp);
    }

    @Test
    void testFromCodeForInvalidCode() {
        // 无效代码应返回默认值 ALL_PEACE（对应 C++ 的 eGOCamp_AllPeace = 0）
        GameObjectCamp camp =
            new GameObjectCampService(new com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectCampQueryDao())
                .fromCode(999);
        assertEquals(GameObjectCamp.ALL_PEACE, camp);
    }

    @Test
    void testGetCode() {
        // 测试 getCode 方法
        assertEquals(-1, GameObjectCamp.ALL_ENEMY.getCode());
        assertEquals(0, GameObjectCamp.ALL_PEACE.getCode());
        assertEquals(1, GameObjectCamp.CAMP_1.getCode());
        assertEquals(2, GameObjectCamp.CAMP_2.getCode());
        assertEquals(3, GameObjectCamp.CAMP_3.getCode());
        assertEquals(4, GameObjectCamp.CAMP_4.getCode());
        assertEquals(5, GameObjectCamp.CAMP_5.getCode());
        assertEquals(6, GameObjectCamp.CAMP_6.getCode());
    }
}
