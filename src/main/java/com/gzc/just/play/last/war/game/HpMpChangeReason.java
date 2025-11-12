package com.gzc.just.play.last.war.game;

/**
 * 血量魔法值变化原因枚举
 */
public enum HpMpChangeReason {
    NONE(0, "无"),
    HURT(1, "受到伤害"),
    RECOVER(2, "自然回复"),
    SKILL(3, "技能效果"),
    ITEM(4, "物品效果"),
    BUFF(5, "Buff效果"),
    DEBUFF(6, "Debuff效果"),
    LEVEL_UP(7, "升级"),
    RESURRECT(8, "复活"),
    TURRET(9, "防御塔攻击"),
    MONSTER(10, "野怪攻击"),
    MINION(11, "小兵攻击"),
    NEUTRAL(12, "中立单位攻击"),
    EXECUTE(13, "处决"),
    SUICIDE(14, "自杀");
    
    private final int value;
    private final String description;
    
    HpMpChangeReason(int value, String description) {
        this.value = value;
        this.description = description;
    }
    
    public int getValue() {
        return value;
    }
    
    public String getDescription() {
        return description;
    }
    
    public static HpMpChangeReason fromValue(int value) {
        for (HpMpChangeReason reason : values()) {
            if (reason.value == value) {
                return reason;
            }
        }
        return NONE; // 默认无原因
    }
}