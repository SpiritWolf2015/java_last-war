package com.gzc.just.play.last.war.sceneserver.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * SS 本地配置加载回归测试（对应 C++ SSCfgMgr 本地加载与 SSCfgMgrExt）。
 */
@DisplayName("SsLocalCfgManager：SS 本地配置加载")
class SsLocalCfgManagerTest {

    private static SsLocalCfgManager manager;

    @BeforeAll
    static void loadAll() {
        manager = new SsLocalCfgManager();
        manager.init();
    }

    @Test
    @DisplayName("地图物件与地图内布点配置 SHALL 全部加载")
    void loadsMapRelatedTables() {
        assertNonEmpty("MapObjCfg");
        assertNonEmpty("SS_HeroBirthConfig");
        assertNonEmpty("SS_SoldierWaypoints");
        assertNonEmpty("SS_MapBaseConfig");
        assertNonEmpty("SS_AltarConfig");
        assertNonEmpty("SS_DelayConfig");
        assertNonEmpty("SS_CreepsConfig");
    }

    @Test
    @DisplayName("新手引导配置 SHALL 全部加载")
    void loadsGuideTables() {
        assertNonEmpty("SS_bornhero");
        assertNonEmpty("SS_bornnpc");
        assertNonEmpty("SS_userHero");
        assertNonEmpty("SS_BuildBeHurt");
    }

    @Test
    @DisplayName("条目 SHALL 保留属性与子元素字段")
    void rowsKeepFields() {
        assertTrue(manager.getTable("SS_MapBaseConfig").stream()
                .anyMatch(row -> !row.isEmpty()), "每行应至少包含一个字段");
    }

    private static void assertNonEmpty(String table) {
        assertFalse(manager.getTable(table).isEmpty(), table + " 不应为空");
    }

    @Test
    @DisplayName("快照 SHALL 覆盖全部已注册表")
    void snapshotCoversAllTables() {
        Map<String, Integer> snapshot = manager.snapshot();
        assertEquals(11, snapshot.size(), "应注册 11 张本地表");
    }
}
