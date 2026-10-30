package com.gzc.just.play.last.war.sceneserver.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 英雄出生点配置回归（对齐 C++ {@code SSCfgMgrExt.cpp:15-80} 的 SS_HeroBirthConfig.xml 解析）。
 *
 * 配置文件与 C++ 同源：{@code cpp_lastwar/conf/CSBattleMgr/MapConfig/SS_HeroBirthConfig.xml}。
 */
@DisplayName("HeroBirthConfigManager：读取 SS_HeroBirthConfig.xml")
class HeroBirthConfigManagerTest {

    @Test
    @DisplayName("mapId 1001 / camp 1：泉水点 7069,5971,10018，朝向 1,0,0")
    void shouldLoadCamp1BornPos() {
        HeroBirthConfigManager.HeroBornPos pos = new HeroBirthConfigManager().getHeroBornPos(1001, 1);

        assertEquals(1001, pos.mapId());
        assertEquals(1, pos.camp());
        assertEquals(7069.0, pos.pos().x, 0.001);
        assertEquals(5971.0, pos.pos().y, 0.001);
        assertEquals(10018.0, pos.pos().z, 0.001);
        assertEquals(1.0, pos.dir().x, 0.001);
        assertEquals(0.0, pos.dir().y, 0.001);
        assertEquals(0.0, pos.dir().z, 0.001);
    }

    @Test
    @DisplayName("mapId 1001 / camp 2：泉水点 23263,5971,9949，朝向 -1,0,-0.2")
    void shouldLoadCamp2BornPos() {
        HeroBirthConfigManager.HeroBornPos pos = new HeroBirthConfigManager().getHeroBornPos(1001, 2);

        assertEquals(1001, pos.mapId());
        assertEquals(2, pos.camp());
        assertEquals(23263.0, pos.pos().x, 0.001);
        assertEquals(5971.0, pos.pos().y, 0.001);
        assertEquals(9949.0, pos.pos().z, 0.001);
        assertEquals(-1.0, pos.dir().x, 0.001);
        assertEquals(-0.2, pos.dir().z, 0.001);
    }

    @Test
    @DisplayName("未知 mapId / camp：回退到可用配置，SHALL NOT 返回零坐标")
    void unknownMapOrCampShouldFallbackToUsablePos() {
        HeroBirthConfigManager manager = new HeroBirthConfigManager();

        HeroBirthConfigManager.HeroBornPos unknownMap = manager.getHeroBornPos(9999, 1);
        assertNotNull(unknownMap);
        assertTrue(unknownMap.pos().x != 0.0 && unknownMap.pos().z != 0.0,
                "回退 SHALL 给出可用坐标，零坐标会让英雄全叠在地图原点");

        HeroBirthConfigManager.HeroBornPos unknownCamp = manager.getHeroBornPos(1001, 9);
        assertNotNull(unknownCamp);
        assertTrue(unknownCamp.pos().x != 0.0 && unknownCamp.pos().z != 0.0,
                "回退 SHALL 给出可用坐标");
        assertTrue(unknownCamp.dir().x != 0.0 || unknownCamp.dir().z != 0.0,
                "回退 SHALL 给出非零朝向");
    }
}
