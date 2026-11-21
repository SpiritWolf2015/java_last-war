package com.gzc.just.play.last.war.sceneserver.config;

/**
 * 飞行/投射物类型（对齐 C++ eSkillModelEmitType_*）。
 * <p>
 * 说明：Java 当前只落地“最小闭环”版本，后续可继续补齐更精确的碰撞/寻敌策略。
 */
public enum FlyEmitType {

    FOLLOW,            // 跟踪目标（对齐 Follow）
    DIRECT,            // 直线飞行（对齐 Direct）
    BOOMERANG,         // 回旋镖（对齐 Boomerang）
    BOUNCE,            // 弹跳（可重复目标）
    BOUNCE_NO_REPEAT,  // 弹跳（不可重复目标）
    AREA,              // 范围飞行（按 interval 命中范围内目标）
    AUTO_FIND          // 自动寻敌（发射时自动选择目标）
}
