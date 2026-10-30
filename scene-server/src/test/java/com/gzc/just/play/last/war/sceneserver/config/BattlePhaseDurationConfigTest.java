package com.gzc.just.play.last.war.sceneserver.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 战前阶段时长配置的回归测试：默认值对齐 C++，配置覆盖与非法值回退。
 */
@DisplayName("战前阶段时长配置 BattlePhaseDurationConfig")
class BattlePhaseDurationConfigTest {

    @Test
    @DisplayName("缺省构造取 C++ 默认值 60 / 10 / 10 秒")
    void defaultsMatchCpp() {
        BattlePhaseDurationConfig cfg = new BattlePhaseDurationConfig();
        assertEquals(60_000L, cfg.getSelectHeroMillis(), "c_tSelectHeroTime = 60000");
        assertEquals(10_000L, cfg.getSelectRuneMillis(), "c_tSelectRuneTime = 10000");
        assertEquals(10_000L, cfg.getLoadingMillis(), "c_tLoadTime = 10000");
    }

    @Test
    @DisplayName("配置值按秒换算为毫秒")
    void configuredSecondsConvertedToMillis() {
        BattlePhaseDurationConfig cfg = new BattlePhaseDurationConfig(2, 3, 4);
        assertEquals(2_000L, cfg.getSelectHeroMillis());
        assertEquals(3_000L, cfg.getSelectRuneMillis());
        assertEquals(4_000L, cfg.getLoadingMillis());
    }

    @Test
    @DisplayName("非法值回退到 C++ 默认值")
    void invalidValueFallsBackToDefault() {
        BattlePhaseDurationConfig cfg = new BattlePhaseDurationConfig(0, -1, 0);
        assertEquals(BattlePhaseDurationConfig.DEFAULT_SELECT_HERO_MS, cfg.getSelectHeroMillis());
        assertEquals(BattlePhaseDurationConfig.DEFAULT_SELECT_RUNE_MS, cfg.getSelectRuneMillis());
        assertEquals(BattlePhaseDurationConfig.DEFAULT_LOADING_MS, cfg.getLoadingMillis());
    }
}
