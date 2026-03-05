package com.gzc.just.play.last.war.sceneserver.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Guide 出兵配置加载")
class GuideBornNpcConfigManagerTest {

    @Test
    @DisplayName("应能从SS_bornnpc.xml读取 step 配置")
    void shouldLoadGuideBornNpcConfigFromXml() {
        GuideBornNpcConfigManager.GuideBornNpcCfg cfg = GuideBornNpcConfigManager.getInstance().getConfig(1000, 15002);
        assertNotNull(cfg);
        assertEquals(2000, cfg.bornSpaceTimeMs());
        assertEquals(25000, cfg.bornAheadTimeMs());
        assertEquals(1, cfg.campId());
        assertEquals(5, cfg.npcTypeIds().size());
        assertEquals(20012, cfg.npcTypeIds().get(0));
        assertTrue(cfg.pathPoints().size() >= 1);
    }
}
