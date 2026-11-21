package com.gzc.just.play.last.war.sceneserver.config;

/** WildMonsterDelayCfg（自 CommonWildMonsterConfigManager 拆分出的顶层类型）。 */
public record WildMonsterDelayCfg(long primaryMonsterDelayMillis,
    long highMonsterDelayMillis,
    long batmanDelayMillis) {
}
