package com.gzc.just.play.last.war.constants;

/**
 * 战斗类型枚举
 * 对应C++中的EBattleType
 */
public enum BattleType {
    FREE(0, "自由中"),
    ROOM(1, "房间中"),
    MATCH(2, "匹配中"),
    GUIDE1(3, "引导1中"),
    GUIDE2(4, "引导2中");
    
    private final int value;
    private final String description;
    
    BattleType(int value, String description) {
        this.value = value;
        this.description = description;
    }
    
    public int getValue() {
        return value;
    }
    
    public String getDescription() {
        return description;
    }
    
    public static BattleType fromValue(int value) {
        for (BattleType type : values()) {
            if (type.value == value) {
                return type;
            }
        }
        return FREE; // 默认值
    }
}