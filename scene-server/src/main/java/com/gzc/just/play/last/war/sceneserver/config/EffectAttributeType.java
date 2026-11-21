package com.gzc.just.play.last.war.sceneserver.config;

/**
 * 属性类型
 */
public enum EffectAttributeType {
    // 基础属性
    MAX_HP, CURRENT_HP, MAX_MP, CURRENT_MP,

    // 攻击属性
    PHYSICAL_ATTACK, MAGIC_ATTACK, CRIT_RATE, CRIT_DAMAGE,

    // 防御属性
    PHYSICAL_DEFENSE, MAGIC_DEFENSE, DODGE_RATE, BLOCK_RATE,

    // 移动属性
    MOVE_SPEED, ATTACK_SPEED,

    // 特殊属性
    LIFE_STEAL, SPELL_VAMP, PENETRATION_PHYSICAL, PENETRATION_MAGIC
}
