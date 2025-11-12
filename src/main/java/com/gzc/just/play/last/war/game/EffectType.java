package com.gzc.just.play.last.war.game;

/**
 * 效果类型枚举
 */
public enum EffectType {
    NONE(0, "无"),
    CUR_HP(1, "当前血量"),
    MAX_HP(2, "最大血量"),
    CUR_MP(3, "当前魔法值"),
    MAX_MP(4, "最大魔法值"),
    ATTACK_POWER(5, "攻击力"),
    DEFENSE_POWER(6, "防御力"),
    MOVE_SPEED(7, "移动速度"),
    ATTACK_SPEED(8, "攻击速度"),
    CRITICAL_RATE(9, "暴击率"),
    CRITICAL_DAMAGE(10, "暴击伤害"),
    INVISIBLE(11, "隐身"),
    ATTACK_RANGE(12, "攻击范围"),
    LIFE_STEAL(13, "生命偷取"),
    COOL_DOWN_REDUCTION(14, "冷却缩减"),
    MAGIC_PENETRATION(15, "法术穿透"),
    ARMOR_PENETRATION(16, "护甲穿透"),
    SPELL_POWER(17, "法术强度"),
    MAGIC_RESIST(18, "魔法抗性"),
    HEALTH_REGEN(19, "生命回复"),
    MANA_REGEN(20, "魔法回复"),
    PHYSICAL_DAMAGE(21, "物理伤害"),
    MAGIC_DAMAGE(22, "魔法伤害");
    
    private final int value;
    private final String description;
    
    EffectType(int value, String description) {
        this.value = value;
        this.description = description;
    }
    
    public int getValue() {
        return value;
    }
    
    public String getDescription() {
        return description;
    }
    
    public static EffectType fromValue(int value) {
        for (EffectType type : values()) {
            if (type.value == value) {
                return type;
            }
        }
        return NONE; // 默认无效果
    }
}