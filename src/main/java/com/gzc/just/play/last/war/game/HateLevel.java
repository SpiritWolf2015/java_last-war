package com.gzc.just.play.last.war.game;

/**
 * 仇恨等级枚举
 */
public enum HateLevel {
    NONE(0, "无仇恨"),
    LOW(1, "低仇恨"),
    MEDIUM(2, "中等仇恨"),
    HIGH(3, "高仇恨"),
    HIGHEST(4, "最高仇恨");
    
    private final int value;
    private final String description;
    
    HateLevel(int value, String description) {
        this.value = value;
        this.description = description;
    }
    
    public int getValue() {
        return value;
    }
    
    public String getDescription() {
        return description;
    }
    
    public static HateLevel fromValue(int value) {
        for (HateLevel level : values()) {
            if (level.value == value) {
                return level;
            }
        }
        return NONE; // 默认无仇恨
    }
}