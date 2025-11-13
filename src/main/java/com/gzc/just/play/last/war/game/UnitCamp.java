package com.gzc.just.play.last.war.game;

/**
 * 单位阵营枚举
 */
public enum UnitCamp {
    TEAM_1(1, "队伍1"),
    TEAM_2(2, "队伍2"),
    NEUTRAL(3, "中立");
    
    private final int value;
    private final String description;
    
    UnitCamp(int value, String description) {
        this.value = value;
        this.description = description;
    }
    
    public int getValue() {
        return value;
    }
    
    public String getDescription() {
        return description;
    }
    
    public static UnitCamp fromValue(int value) {
        for (UnitCamp camp : values()) {
            if (camp.value == value) {
                return camp;
            }
        }
        return NEUTRAL; // 默认中立
    }
    
    /**
     * 检查是否为敌对阵营
     */
    public boolean isEnemy(UnitCamp other) {
        if (this == NEUTRAL || other == NEUTRAL) {
            return false;
        }
        return this != other;
    }
}
