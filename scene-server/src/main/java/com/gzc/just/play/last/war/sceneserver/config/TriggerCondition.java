package com.gzc.just.play.last.war.sceneserver.config;

/**
 * 触发条件
 */
public enum TriggerCondition {
    NONE,           // 无条件
    ON_HIT,         // 命中时
    ON_CRIT,        // 暴击时
    ON_KILL,        // 击杀时
    ON_LOW_HP,      // 低血量时
    ON_FULL_HP,     // 满血量时
    ON_CAST         // 施法时
}
