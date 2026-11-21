package com.gzc.just.play.last.war.sceneserver.move.astar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 导航地图回归：兜底地图尺寸 + C++ {@code .map} 解析。
 *
 * 背景：早先 {@code createDefaultBattleMap()} 只有 {@code [-2000,2000)}，而英雄出生点来自
 * {@code SS_HeroBirthConfig.xml}（mapId 1001 的泉水点是 {@code 7069,5971,10018} /
 * {@code 23263,5971,9949}），全部落在兜底地图之外 → {@code isStaticBlockedAt} 越界返回 true →
 * {@code GameUnit} 的起步预检一律失败 → 英雄原地踏步、AI 只转向不移动。
 */
@DisplayName("导航地图：兜底覆盖范围与 .map 解析")
class NavMapFallbackCoverageTest {

    @Test
    @DisplayName("兜底地图 SHALL 不阻挡 SS_HeroBirthConfig 的泉水出生点")
    void fallbackMapShouldNotBlockSpawnPoints() {
        GridNavMap map = new GridNavMapFactory().createDefaultBattleMap();

        // 泉水点 + C++ 的半径 200 环形偏移后的实际出生点
        assertFalse(map.isStaticBlockedAt(7069, 10018), "camp1 泉水点 SHALL 可走");
        assertFalse(map.isStaticBlockedAt(23263, 9949), "camp2 泉水点 SHALL 可走");
        assertFalse(map.isStaticBlockedAt(7269, 10018), "camp1 实际出生点 SHALL 可走");
        assertFalse(map.isStaticBlockedAt(23463, 9949), "camp2 实际出生点 SHALL 可走");
    }

    @Test
    @DisplayName("兜底地图 SHALL 覆盖 C++ 地图世界范围，越界仍判阻挡")
    void fallbackMapShouldBlockOutsideWorld() {
        GridNavMap map = new GridNavMapFactory().createDefaultBattleMap();

        assertEquals(GridNavMap.FALLBACK_CELL_SIZE, map.getCellSize(), 0.001, "SHALL 对齐 C++ c_n32CellSize=100");
        assertEquals(GridNavMap.FALLBACK_CELL_NUM_X, map.getWidth(), "SHALL 对齐 1001.map 的 300 格");
        assertEquals(GridNavMap.FALLBACK_CELL_NUM_Z, map.getHeight(), "SHALL 对齐 1001.map 的 200 格");

        assertTrue(map.isStaticBlockedAt(-1, 10018), "x<0 SHALL 越界阻挡");
        assertTrue(map.isStaticBlockedAt(30000, 10018), "x>=30000 SHALL 越界阻挡");
        assertTrue(map.isStaticBlockedAt(7069, -1), "z<0 SHALL 越界阻挡");
        assertTrue(map.isStaticBlockedAt(7069, 20000), "z>=20000 SHALL 越界阻挡");
    }

    @Test
    @DisplayName(".map 文件解析：header 与 block 数组")
    void shouldParseMapFileHeaderAndBlocks(@TempDir Path tempDir) throws IOException {
        // 3(x) x 2(z) 的小地图，仅 (x=1,z=1) 一格阻挡
        ByteBuffer buf = ByteBuffer.allocate(12 + 6).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(9999);
        buf.putInt(3);
        buf.putInt(2);
        buf.put(new byte[]{0, 0, 0, 0, 1, 0});
        Path file = tempDir.resolve("9999.map");
        Files.write(file, buf.array());

        GridNavMap map = invokeLoadFromFile(9999, file);

        assertNotNull(map);
        assertEquals(3, map.getWidth());
        assertEquals(2, map.getHeight());
        assertEquals(MapFileNavMapLoader.DEFAULT_CELL_SIZE, map.getCellSize(), 0.001);
        assertTrue(map.isStaticBlockedAt(150, 150), "(x=1,z=1) 格子 SHALL 阻挡");
        assertFalse(map.isStaticBlockedAt(50, 50), "(x=0,z=0) 格子 SHALL 可走");
        assertFalse(map.isStaticBlockedAt(250, 50), "(x=2,z=0) 格子 SHALL 可走");
    }

    @Test
    @DisplayName("工作区能定位到 1001.map 时：尺寸 300x200 且出生点可走")
    void realMap1001ShouldBeLoadableWhenPresent() {
        GridNavMap map = new MapFileNavMapLoader().tryLoad(1001);
        assumeTrue(map != null, "未找到 cpp_lastwar/conf/CSBattleMgr/Map/1001.map，跳过");

        assertEquals(300, map.getWidth());
        assertEquals(200, map.getHeight());
        assertFalse(map.isStaticBlockedAt(7269, 10018), "camp1 出生点 SHALL 可走");
        assertFalse(map.isStaticBlockedAt(23463, 9949), "camp2 出生点 SHALL 可走");
    }

    private static GridNavMap invokeLoadFromFile(int mapId, Path file) {
        try {
            Method m = MapFileNavMapLoader.class.getDeclaredMethod("loadFromFile", int.class, Path.class);
            m.setAccessible(true);
            return (GridNavMap) m.invoke(new MapFileNavMapLoader(), mapId, file);
        } catch (Exception e) {
            throw new RuntimeException("Failed to invoke MapFileNavMapLoader.loadFromFile", e);
        }
    }
}
