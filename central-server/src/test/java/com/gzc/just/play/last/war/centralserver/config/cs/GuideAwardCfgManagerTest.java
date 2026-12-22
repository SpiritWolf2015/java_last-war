package com.gzc.just.play.last.war.centralserver.config.cs;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 引导战奖励配置加载回归（Scenario S23）。 */
@DisplayName("GuideAwardCfgManager：CS_Award.xml 按 mapId 加载（S23）")
class GuideAwardCfgManagerTest {

    private static GuideAwardCfgManager manager;

    @BeforeAll
    static void loadAll() {
        manager = new GuideAwardCfgManager();
        manager.init();
    }

    @Test
    @DisplayName("S23 mapId=1000 SHALL 取到七字段配置")
    void s23_knownMapShallLoadSevenFields() {
        GuideAwardCfg cfg = manager.getGuideAwardInfo(1000);

        assertEquals(1001, cfg.getTaskId());
        assertEquals(2540, cfg.getGold());
        assertEquals(150, cfg.getExp());
        assertEquals(0, cfg.getDiamond());
        assertEquals(0, cfg.getHeroid());
        assertEquals(0, cfg.getRuneid());
        assertEquals(0, cfg.getSkinid());
    }

    @Test
    @DisplayName("S23 未登记 mapId SHALL 返回全零配置")
    void s23_unknownMapShallReturnZeroCfg() {
        GuideAwardCfg cfg = manager.getGuideAwardInfo(9999);

        assertEquals(0, cfg.getTaskId());
        assertEquals(0, cfg.getGold());
        assertEquals(0, cfg.getDiamond());
        assertEquals(0, cfg.getHeroid());
        assertEquals(0, cfg.getRuneid());
        assertEquals(0, cfg.getSkinid());
        assertEquals(0, cfg.getExp());
    }
}
