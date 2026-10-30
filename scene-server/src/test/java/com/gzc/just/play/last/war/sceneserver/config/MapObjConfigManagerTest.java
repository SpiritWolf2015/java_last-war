package com.gzc.just.play.last.war.sceneserver.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;

/**
 * {@link MapObjConfigManager} 单元测试。
 * <p>验证 {@code SS_MapObjConfig.xml} 数据加载正确。
 */
class MapObjConfigManagerTest {

    @AfterEach
    void tearDown() throws Exception {
        // 重置单例状态，确保测试隔离
        MapObjConfigManager instance = new MapObjConfigManager();
        Field cfgByMapField = MapObjConfigManager.class.getDeclaredField("cfgByMap");
        cfgByMapField.setAccessible(true);
        Map<?, ?> map = (Map<?, ?>) cfgByMapField.get(instance);
        map.clear();
        // 重新加载
        Method loadDefaults = MapObjConfigManager.class.getDeclaredMethod("loadDefaults");
        loadDefaults.setAccessible(true);
        loadDefaults.invoke(instance);
    }

    @Test
    void testGetConfigs_map1000_returns12Entries() {
        List<MapObjConfigManager.MapStaticNpcCfg> configs =
                new MapObjConfigManager().getConfigs(1000);
        assertEquals(12, configs.size(), "MapID=1000 应有 12 个静态 NPC");
    }

    @Test
    void testGetConfigs_map1001_returns14Entries() {
        List<MapObjConfigManager.MapStaticNpcCfg> configs =
                new MapObjConfigManager().getConfigs(1001);
        assertEquals(14, configs.size(), "MapID=1001 应有 14 个静态 NPC");
    }

    @Test
    void testGetConfigs_map1002_returns12Entries() {
        List<MapObjConfigManager.MapStaticNpcCfg> configs =
                new MapObjConfigManager().getConfigs(1002);
        assertEquals(12, configs.size(), "MapID=1002 应有 12 个静态 NPC");
    }

    @Test
    void testGetConfigs_unknownMap_returnsEmptyList() {
        List<MapObjConfigManager.MapStaticNpcCfg> configs =
                new MapObjConfigManager().getConfigs(9999);
        assertTrue(configs.isEmpty(), "未知 MapID 应返回空列表");
    }

    @Test
    void testGetConfig_map1000_objIdx100_altar() {
        MapObjConfigManager.MapStaticNpcCfg cfg =
                new MapObjConfigManager().getConfig(1000, 100);
        assertNotNull(cfg, "应找到 ObjIdx=100 的配置");
        assertEquals(21006, cfg.objTypeId(), "ObjIdx=100 应为祭坛 typeId=21006");
        assertEquals(1, cfg.campId(), "ObjIdx=100 应为阵营 1");
        assertEquals(new Position(6269, 6000, 9998), cfg.bornPos());
    }

    @Test
    void testGetConfig_map1000_objIdx101_base() {
        MapObjConfigManager.MapStaticNpcCfg cfg =
                new MapObjConfigManager().getConfig(1000, 101);
        assertNotNull(cfg, "应找到 ObjIdx=101 的配置");
        assertEquals(21002, cfg.objTypeId(), "ObjIdx=101 应为基地 typeId=21002");
        assertEquals(0, cfg.campId(), "基地阵营应为 0（中立/野怪）");
    }

    @Test
    void testGetConfig_map1000_objIdx104_tower() {
        MapObjConfigManager.MapStaticNpcCfg cfg =
                new MapObjConfigManager().getConfig(1000, 104);
        assertNotNull(cfg, "应找到 ObjIdx=104 的配置");
        assertEquals(21004, cfg.objTypeId(), "ObjIdx=104 应为箭塔 typeId=21004");
        assertEquals(1, cfg.campId());
        assertEquals(new Position(11248, 6006, 9576), cfg.bornPos());
    }

    @Test
    void testGetConfig_map1001_objIdx1_altar() {
        MapObjConfigManager.MapStaticNpcCfg cfg =
                new MapObjConfigManager().getConfig(1001, 1);
        assertNotNull(cfg, "应找到 ObjIdx=1 的配置");
        assertEquals(21006, cfg.objTypeId(), "ObjIdx=1 应为祭坛 typeId=21006");
        assertEquals(1, cfg.campId());
        assertEquals(new Position(9029, 5981, 10004), cfg.bornPos());
    }

    @Test
    void testGetConfig_notFound_returnsNull() {
        MapObjConfigManager.MapStaticNpcCfg cfg =
                new MapObjConfigManager().getConfig(1000, 999);
        assertNull(cfg, "不存在的 ObjIdx 应返回 null");
    }

    @Test
    void testAllEntries_haveValidFields() {
        MapObjConfigManager manager = new MapObjConfigManager();
        for (int mapId : new int[]{1000, 1001, 1002}) {
            List<MapObjConfigManager.MapStaticNpcCfg> configs = manager.getConfigs(mapId);
            for (MapObjConfigManager.MapStaticNpcCfg cfg : configs) {
                assertTrue(cfg.mapId() > 0, "mapId 应有效");
                assertTrue(cfg.objTypeId() > 0, "objTypeId 应有效");
                assertTrue(cfg.objIdx() > 0, "objIdx 应有效");
                assertNotNull(cfg.bornPos(), "bornPos 不应为 null");
                assertNotNull(cfg.bornDir(), "bornDir 不应为 null");
            }
        }
    }
}
