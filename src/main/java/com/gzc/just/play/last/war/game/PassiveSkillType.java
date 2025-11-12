package com.gzc.just.play.last.war.game;

/**
 * 被动技能触发类型枚举
 */
public enum PassiveSkillType {
    NONE(0, "无触发"),
    ON_ATTACK(1, "攻击时触发"),
    ON_BE_ATTACKED(2, "被攻击时触发"),
    ON_KILL(3, "击杀时触发"),
    ON_DIE(4, "死亡时触发"),
    ON_SKILL_USED(5, "使用技能时触发"),
    ON_HP_LOW(6, "血量低时触发"),
    ON_MP_LOW(7, "魔法值低时触发"),
    ON_BUFF_ADDED(8, "添加Buff时触发"),
    ON_BUFF_REMOVED(9, "移除Buff时触发"),
    ON_LEVEL_UP(10, "升级时触发"),
    PERIODIC(11, "周期性触发"),
    ON_CRITICAL(12, "暴击时触发"),
    ON_DODGE(13, "闪避时触发"),
    ON_STUN(14, "眩晕时触发"),
    ON_HEAL(15, "治疗时触发"),
    ON_MOVE(16, "移动时触发");
    
    private final int value;
    private final String description;
    
    PassiveSkillType(int value, String description) {
        this.value = value;
        this.description = description;
    }
    
    public int getValue() {
        return value;
    }
    
    public String getDescription() {
        return description;
    }
    
    public static PassiveSkillType fromValue(int value) {
        for (PassiveSkillType type : values()) {
            if (type.value == value) {
                return type;
            }
        }
        return NONE; // 默认无触发
    }
}