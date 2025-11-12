package com.gzc.just.play.last.war.constants;

/**
 * 战斗状态枚举
 * 对应C++中的ESSBattleState
 */
public enum BattleState {
    SELECT_HERO(0, "选英雄阶段"),
    SELECT_RUNE(1, "选符文阶段"),
    LOADING(2, "加载阶段"),
    PLAYING(3, "游戏进行中"),
    FINISHED(4, "战斗结束");
    
    private final int value;
    private final String description;
    
    BattleState(int value, String description) {
        this.value = value;
        this.description = description;
    }
    
    public int getValue() {
        return value;
    }
    
    public String getDescription() {
        return description;
    }
    
    public static BattleState fromValue(int value) {
        for (BattleState state : values()) {
            if (state.value == value) {
                return state;
            }
        }
        return SELECT_HERO; // 默认值
    }
}