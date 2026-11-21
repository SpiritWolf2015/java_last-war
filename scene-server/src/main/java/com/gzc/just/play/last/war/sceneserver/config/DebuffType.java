package com.gzc.just.play.last.war.sceneserver.config;

/**
 * Debuff类型
 */
public enum DebuffType {
    NONE,               // 无Debuff
    ATTACK_REDUCTION,   // 攻击力降低
    DEFENSE_REDUCTION,  // 防御力降低
    SPEED_REDUCTION,    // 移动速度降低
    DAMAGE_OVER_TIME,   // 持续伤害
    STUN,               // 眩晕
    SILENCE,            // 沉默
    ROOT,               // 定身
    BLIND,              // 致盲
    POISON,             // 中毒
    BURN,               // 灼烧
    FREEZE              // 冰冻
}
