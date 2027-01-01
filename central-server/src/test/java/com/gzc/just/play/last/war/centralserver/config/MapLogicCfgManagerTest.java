package com.gzc.just.play.last.war.centralserver.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 移植 C++ `CCSCfgMgr::LoadMapLogicCfg` / `CFunction::SplitInt` 的回归测试。
 */
@DisplayName("地图逻辑配置加载")
class MapLogicCfgManagerTest {

    /** SplitInt 解析入口的实例承载者。 */
    private final MapLogicCfgManager configManager = new MapLogicCfgManager();

    @Test
    @DisplayName("SplitInt 解析 3V3 为 [3,3]")
    void splitIntParses3v3() {
        int[] buff = new int[10];
        int found = configManager.splitInt("3V3", buff);

        assertEquals(2, found);
        assertEquals(3, buff[0]);
        assertEquals(3, buff[1]);
    }

    @Test
    @DisplayName("SplitInt 解析 1V5 与 5V5")
    void splitIntParsesOtherModels() {
        int[] buff = new int[10];

        assertEquals(2, configManager.splitInt("1V5", buff));
        assertEquals(1, buff[0]);
        assertEquals(5, buff[1]);

        int[] buff2 = new int[10];
        assertEquals(2, configManager.splitInt("5V5", buff2));
        assertEquals(5, buff2[0]);
        assertEquals(5, buff2[1]);
    }

    @Test
    @DisplayName("SplitInt 对空串与非数字串返回 0")
    void splitIntHandlesNoDigits() {
        assertEquals(0, configManager.splitInt("", new int[10]));
        assertEquals(0, configManager.splitInt("ABC", new int[10]));
        assertEquals(0, configManager.splitInt(null, new int[10]));
        assertEquals(0, configManager.splitInt("3V3", new int[0]));
    }

    @Test
    @DisplayName("SplitInt 处理负号")
    void splitIntHandlesNegative() {
        int[] buff = new int[10];
        int found = configManager.splitInt("a-12b3", buff);

        assertEquals(2, found);
        assertEquals(-12, buff[0]);
        assertEquals(3, buff[1]);
    }

    @Test
    @DisplayName("从 classpath 加载 MapLoadCfg.xml，三个地图全部就位")
    void loadsAllMapsFromXml() {
        MapLogicCfgManager manager = new MapLogicCfgManager();
        manager.loadMapLogicCfg();

        for (int mapId : new int[]{1001, 1002, 1000}) {
            SMapLogicCfg cfg = manager.getMapLogicCfg(mapId);
            assertNotNull(cfg, "mapId " + mapId + " 应存在于配置中");
            assertEquals(mapId, cfg.getMapId());
            assertEquals(6, cfg.getSeatCount(), "mapId " + mapId + " 的 PlayerNum 应为 6");
            assertEquals(List.of(3, 3), cfg.getPlayerModel(), "mapId " + mapId + " 的 PlayerMode 应为 3V3");
            assertFalse(cfg.getMapName().isBlank(), "mapId " + mapId + " 应有地图名");
        }
    }

    @Test
    @DisplayName("SeatCount 恒等于 PlayerModel 各项之和（C++ Assert 的等价保证）")
    void seatCountEqualsSumOfPlayerModel() {
        MapLogicCfgManager manager = new MapLogicCfgManager();
        manager.loadMapLogicCfg();

        for (int mapId : new int[]{1001, 1002, 1000}) {
            SMapLogicCfg cfg = manager.getMapLogicCfg(mapId);
            assertNotNull(cfg);
            int sum = cfg.getPlayerModel().stream().mapToInt(Integer::intValue).sum();
            assertEquals(cfg.getSeatCount(), sum);
        }
    }

    @Test
    @DisplayName("1001 的 ShowPic 为 135（验证 XML 字段解析）")
    void parsesShowPic() {
        MapLogicCfgManager manager = new MapLogicCfgManager();
        manager.loadMapLogicCfg();

        assertEquals(135, manager.getMapLogicCfg(1001).getMapPic());
    }
}
