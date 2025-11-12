package com.gzc.just.play.last.war.game;

/**
 * 视野对象类型枚举
 */
public enum SightObjectType {
    INSENSITIVE(0, "不敏感"),
    SENSITIVE(1, "敏感"),
    HERO(2, "英雄"),
    NPC(3, "NPC"),
    SOLDIER(4, "小兵"),
    BUILDING(5, "建筑");
    
    private final int value;
    private final String description;
    
    SightObjectType(int value, String description) {
        this.value = value;
        this.description = description;
    }
    
    public int getValue() {
        return value;
    }
    
    public String getDescription() {
        return description;
    }
    
    public static SightObjectType fromValue(int value) {
        for (SightObjectType type : values()) {
            if (type.value == value) {
                return type;
            }
        }
        return INSENSITIVE; // 默认不敏感
    }
}