package com.gzc.just.play.last.war.sceneserver.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@DisplayName("通用野怪配置加载")
class CommonWildMonsterConfigManagerTest {

    @Test
    @DisplayName("应能从 SS_CreepsConfig.xml 读取刷新点配置")
    void shouldLoadSpawnConfigFromXml() {
        CommonWildMonsterConfigManager mgr = CommonWildMonsterConfigManager.getInstance();
        var list = mgr.getSpawnConfigs(1000);
        assertFalse(list.isEmpty());

        CommonWildMonsterConfigManager.CommonWildMonsterSpawnCfg first = list.get(0);
        assertEquals(100, first.pointId());
        assertEquals(1, first.level());
        assertEquals(1, first.num());
        assertEquals(30000, first.refreshTimeMillis());
        assertFalse(first.npcTypeIds().isEmpty());
    }

    @Test
    @DisplayName("应能从 SS_DelayConfig.xml 读取野怪等级延迟")
    void shouldLoadDelayConfigFromXml() {
        CommonWildMonsterConfigManager mgr = CommonWildMonsterConfigManager.getInstance();

        CommonWildMonsterConfigManager.WildMonsterDelayCfg map1000 = mgr.getDelayConfig(1000);
        assertNotNull(map1000);
        assertEquals(0, map1000.primaryMonsterDelayMillis());
        assertEquals(60000, map1000.highMonsterDelayMillis());

        CommonWildMonsterConfigManager.WildMonsterDelayCfg map1001 = mgr.getDelayConfig(1001);
        assertNotNull(map1001);
        assertEquals(15000, map1001.primaryMonsterDelayMillis());
        assertEquals(60000, map1001.highMonsterDelayMillis());
    }
}
