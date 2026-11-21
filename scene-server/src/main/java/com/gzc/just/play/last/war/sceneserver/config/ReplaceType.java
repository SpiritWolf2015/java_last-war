package com.gzc.just.play.last.war.sceneserver.config;

/**
 * Buff 叠加/覆盖策略（对齐 C++ `EReplaceType`）。
 */
public enum ReplaceType {
    NONE,
    /** 不可堆叠：新 buff 失效。 */
    FORBID,
    /** 刷新时间：旧 buff 加层(若未满)并 ResetTime，新 buff 失效。 */
    RESET,
    /** 多实例并存：允许多个同 Buff 并存，但超过次数上限则新 buff 失效。 */
    SINGLE_CALCULATE
}
