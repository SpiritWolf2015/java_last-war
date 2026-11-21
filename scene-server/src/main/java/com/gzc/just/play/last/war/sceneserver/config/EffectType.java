package com.gzc.just.play.last.war.sceneserver.config;

/**
 * 效果类型
 */
public enum EffectType {
    DAMAGE,         // 伤害
    HEAL,           // 治疗
    BUFF,           // 增益
    DEBUFF,         // 减益
    CONTROL,        // 控制
    RANGE,          // 范围/场域（对齐 C++ SSSkillEffect_Range）
    FLY,            // 投射物/飞行（对齐 C++ SSSkillEffect_Fly）
    LEADING,        // 引导（对齐 C++ SSSkillEffect_Leading）
    LINK,           // 连线/牵引（对齐 C++ SSSkillEffect_Link）
    SWITCH,         // 开关类效果（对齐 C++ SSSkillEffect_Switch，依赖被动技能系统）
    SUMMON,         // 召唤
    PURIFY,         // 净化/驱散
    MOVE,           // 位移/强制移动（对齐 C++ SSSkillEffect_Move）
    TELEPORT,       // 传送
    SHIELD          // 护盾
}
