package com.gzc.just.play.last.war.sceneserver.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@DisplayName("祭坛出兵配置加载")
class AltarBornNpcConfigManagerTest {

    @Test
    @DisplayName("应能从 XML 读取祭坛出生点与路径配置")
    void shouldLoadAltarBornConfigFromXml() {
        AltarBornNpcConfigManager mgr = AltarBornNpcConfigManager.getInstance();
        AltarBornNpcConfigManager.AltarBornNpcCfg cfg = mgr.getConfig(1000, 102);
        assertNotNull(cfg);
        assertEquals(102, cfg.altarId());
        assertEquals(1, cfg.pathId());
        assertEquals(30000, cfg.bornSpaceTimeMillis());
        assertEquals(1, cfg.bornNum());
        assertEquals(-1, cfg.maxBornNum());
        assertEquals(8334, (int) cfg.bornPos().getX());
        assertFalse(cfg.pathPoints().isEmpty());
    }

    @Test
    @DisplayName("应能从 SS_DelayConfig.xml 读取祭坛首延迟")
    void shouldLoadAltarDelayConfigFromXml() {
        AltarBornNpcConfigManager mgr = AltarBornNpcConfigManager.getInstance();
        AltarBornNpcConfigManager.AltarDelayCfg cfg = mgr.getDelayConfig(1000);
        assertNotNull(cfg);
        assertEquals(3000, cfg.firstBornDelayMillis());
    }
}
