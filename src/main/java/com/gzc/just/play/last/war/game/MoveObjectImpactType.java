package com.gzc.just.play.last.war.game;

/**
 * 移动对象碰撞类型枚举
 */
public enum MoveObjectImpactType {
    NONE(0, "无碰撞"),
    INDIVIDUAL(1, "个体"),
    GROUP(2, "群体"),
    ALL(3, "全体");
    
    private final int value;
    private final String description;
    
    MoveObjectImpactType(int value, String description) {
        this.value = value;
        this.description = description;
    }
    
    public int getValue() {
        return value;
    }
    
    public String getDescription() {
        return description;
    }
    
    public static MoveObjectImpactType fromValue(int value) {
        for (MoveObjectImpactType type : values()) {
            if (type.value == value) {
                return type;
            }
        }
        return NONE; // 默认无碰撞
    }
}