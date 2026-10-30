package com.gzc.just.play.last.war.sceneserver.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 战前阶段（选英雄 / 选符文 / 加载）的持续时间，单位秒。
 *
 * 对应 C++ `CSSBattle` 的编译期常量 `c_tSelectHeroTime` / `c_tSelectRuneTime` / `c_tLoadTime`
 * （`SceneServer/SSBattleMgr/SSBattle.h:145-147`，取值 60000 / 10000 / 10000 毫秒）。
 * 缺省值与原件一致；显式配置后按配置值推进，便于联调时缩短等待。
 */
@Component("battlePhaseDurationConfig")
public class BattlePhaseDurationConfig {

    private static final Logger LOGGER = LoggerFactory.getLogger(BattlePhaseDurationConfig.class);

    /** C++ c_tSelectHeroTime = 60000 */
    public static final long DEFAULT_SELECT_HERO_MS = 60_000L;
    /** C++ c_tSelectRuneTime = 10000 */
    public static final long DEFAULT_SELECT_RUNE_MS = 10_000L;
    /** C++ c_tLoadTime = 10000 */
    public static final long DEFAULT_LOADING_MS = 10_000L;

    private final long selectHeroMillis;
    private final long selectRuneMillis;
    private final long loadingMillis;

    /** 缺省构造：三档均取 C++ 默认值（单测与未装配场景使用） */
    public BattlePhaseDurationConfig() {
        this.selectHeroMillis = DEFAULT_SELECT_HERO_MS;
        this.selectRuneMillis = DEFAULT_SELECT_RUNE_MS;
        this.loadingMillis = DEFAULT_LOADING_MS;
    }

    @Autowired
    public BattlePhaseDurationConfig(
            @Value("${lastwar.battle.phase.select-hero-seconds:60}") int selectHeroSeconds,
            @Value("${lastwar.battle.phase.select-rune-seconds:10}") int selectRuneSeconds,
            @Value("${lastwar.battle.phase.loading-seconds:10}") int loadingSeconds) {
        this.selectHeroMillis = toMillis("select-hero-seconds", selectHeroSeconds, DEFAULT_SELECT_HERO_MS);
        this.selectRuneMillis = toMillis("select-rune-seconds", selectRuneSeconds, DEFAULT_SELECT_RUNE_MS);
        this.loadingMillis = toMillis("loading-seconds", loadingSeconds, DEFAULT_LOADING_MS);
    }

    public long getSelectHeroMillis() {
        return selectHeroMillis;
    }

    public long getSelectRuneMillis() {
        return selectRuneMillis;
    }

    public long getLoadingMillis() {
        return loadingMillis;
    }

    private static long toMillis(String name, int seconds, long defaultMillis) {
        if (seconds <= 0) {
            LOGGER.warn("Invalid lastwar.battle.phase.{}={}, fallback to {}ms (C++ default)",
                    name, seconds, defaultMillis);
            return defaultMillis;
        }
        return seconds * 1000L;
    }
}
