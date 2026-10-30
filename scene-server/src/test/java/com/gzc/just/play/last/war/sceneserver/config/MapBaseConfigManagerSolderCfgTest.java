package com.gzc.just.play.last.war.sceneserver.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("兵线出兵配置解析（对齐 C++ SMapSolderInfoCfg / SSolderGoWayPointCfg）")
class MapBaseConfigManagerSolderCfgTest {

    private final MapBaseConfigManager cfgManager = new MapBaseConfigManager();

    private final AltarBornNpcConfigManager altarCfgManager = new AltarBornNpcConfigManager();

    @Test
    @DisplayName("map1001 WayID=1 的 13 个字段应与 SS_MapBaseConfig.xml 逐项对应")
    void solderBornCfgFieldsShouldMatchXml() {
        MapBaseConfigManager.SolderBornCfg cfg = cfgManager.getSolderBornCfg(1001, 1);
        assertNotNull(cfg, "map1001 应有 WayID=1 的兵线配置");

        assertEquals(1, cfg.pathId());
        assertEquals(6, cfg.baseBuildIdx(), "BaseID");
        assertEquals(4, cfg.totalSolder(), "BatmanTotal");
        assertEquals(30000L, cfg.solderTimeSpaceMillis(), "BatchBatmanInterval");
        assertEquals(1000L, cfg.everyTimeSpaceMillis(), "SingleBatmanInterval");
        assertEquals(4, cfg.chariotSolderBornTimes(), "SiegeVehicles");
        assertEquals(List.of(20010, 20010, 20010, 20011), cfg.solderIdx(), "BatmanID");
        assertEquals(20020, cfg.chariotSolderIdx(), "SiegeVehiclesID");
        assertEquals(List.of(20016, 20016, 20016, 20017), cfg.superSolderIdx(), "SuperBatmanID");
        assertEquals(List.of(8), cfg.superAltarIdx(), "SuperBatmanAltar");
        assertEquals(2, cfg.superSolderPathId(), "SuperBatmanWay");

        assertEquals(21182.0, cfg.bornPos().getX(), "SoliderBornPoint X");
        assertEquals(6006.0, cfg.bornPos().getY(), "SoliderBornPoint Y");
        assertEquals(9299.0, cfg.bornPos().getZ(), "SoliderBornPoint Z");
        assertEquals(-0.2, cfg.bornDir().getX(), 1e-6, "BatmanOrientation X");
        assertEquals(0.0, cfg.bornDir().getY(), 1e-6, "BatmanOrientation Y");
        assertEquals(1.0, cfg.bornDir().getZ(), 1e-6, "BatmanOrientation Z");
    }

    @Test
    @DisplayName("map1001 应有 4 条兵线，按 pathId 升序")
    void listSolderBornCfgShouldBeSortedByPathId() {
        List<MapBaseConfigManager.SolderBornCfg> list = cfgManager.listSolderBornCfg(1001);
        assertEquals(4, list.size());
        assertEquals(List.of(1, 2, 3, 4), list.stream().map(MapBaseConfigManager.SolderBornCfg::pathId).toList());
        // WayID 2/4 是阵营 1 的兵线，WayID 1/3 是阵营 2 的兵线
        assertEquals(List.of(20012, 20012, 20012, 20013), cfgManager.getSolderBornCfg(1001, 2).solderIdx());
        assertEquals(20021, cfgManager.getSolderBornCfg(1001, 2).chariotSolderIdx());
        assertEquals(List.of(20010, 20010, 20010, 20011), cfgManager.getSolderBornCfg(1001, 3).solderIdx());
        assertEquals(List.of(20012, 20012, 20012, 20013), cfgManager.getSolderBornCfg(1001, 4).solderIdx());
    }

    @Test
    @DisplayName("兵线路径点/阵营应来自 SS_SoldierWaypoints.xml")
    void pathPointsAndCampShouldComeFromSoldierWaypointsXml() {
        assertTrue(altarCfgManager.getPathPoints(1001, 1).size() >= 2, "map1001 WayID=1 应有路径点");
        assertEquals(21182.0, altarCfgManager.getPathPoints(1001, 1).get(0).getX());
        assertEquals(9299.0, altarCfgManager.getPathPoints(1001, 1).get(0).getZ());

        assertEquals(2, altarCfgManager.getPathCamp(1001, 1), "map1001 WayID=1 的 Camp");
        assertEquals(1, altarCfgManager.getPathCamp(1001, 2), "map1001 WayID=2 的 Camp");
        assertEquals(2, altarCfgManager.getPathCamp(1001, 3), "map1001 WayID=3 的 Camp");
        assertEquals(1, altarCfgManager.getPathCamp(1001, 4), "map1001 WayID=4 的 Camp");
    }

    @Test
    @DisplayName("首兵延迟应读 SS_DelayConfig.xml 的 BatmanDelay")
    void firstSolderBornDelayShouldComeFromBatmanDelay() {
        assertEquals(15000L, altarCfgManager.getFirstSolderBornDelayMillis(1001));
        assertEquals(15000L, altarCfgManager.getFirstSolderBornDelayMillis(1002));
        assertEquals(0L, altarCfgManager.getFirstSolderBornDelayMillis(1000));
        // 祭坛侧延迟不受影响
        assertEquals(3000L, altarCfgManager.getFirstBornDelayMillis(1001));
    }
}
